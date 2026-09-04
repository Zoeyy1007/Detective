package com.example.detective.llm;

import com.example.detective.exception.LlmProviderException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OpenAiLlmClient implements LlmClient {
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final HttpClient httpClient;
    private final JsonMapper json = JsonMapper.builder().build();

    public OpenAiLlmClient(
            @Value("${app.llm.api-key:}") String apiKey,
            @Value("${app.llm.base-url:https://api.openai.com/v1}") String baseUrl,
            @Value("${app.llm.model:gpt-5.6-luna}") String model
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    }

    @Override
    public LlmResponse generate(LlmRequest request) {
        if (!isAvailable()) {
            throw new LlmProviderException("No language-model API key is configured on the Java backend.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("instructions", request.instructions());
        body.put("input", request.input().stream().map(item -> Map.of(
                "role", item.role(), "content", item.content()
        )).toList());
        body.put("store", false);
        body.put("max_output_tokens", request.maxOutputTokens());
        body.put("reasoning", Map.of("effort", "low"));
        body.put("safety_identifier", request.safetyIdentifier().substring(
                0, Math.min(64, request.safetyIdentifier().length())
        ));
        if (!request.outputSchema().isEmpty()) {
            body.put("text", Map.of(
                    "verbosity", "low",
                    "format", Map.of(
                            "type", "json_schema",
                            "name", request.schemaName(),
                            "strict", true,
                            "schema", request.outputSchema()
                    )
            ));
        } else {
            body.put("text", Map.of("verbosity", "low"));
        }

        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(baseUrl + "/responses"))
                    .timeout(Duration.ofSeconds(90))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            JsonNode payload = json.readTree(response.body());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String message = payload.path("error").path("message").asText("Language-model provider request failed.");
                throw new LlmProviderException(message);
            }
            String outputText = outputText(payload);
            if (outputText.isBlank()) {
                throw new LlmProviderException("The language-model provider returned no text output.");
            }
            Map<String, Object> structured = request.outputSchema().isEmpty()
                    ? Map.of()
                    : json.readValue(outputText, new TypeReference<>() { });
            JsonNode usage = payload.path("usage");
            int promptTokens = usage.path("input_tokens").asInt(0);
            int completionTokens = usage.path("output_tokens").asInt(0);
            return new LlmResponse(
                    outputText,
                    structured,
                    payload.path("model").asText(model),
                    promptTokens,
                    completionTokens,
                    usage.path("total_tokens").asInt(promptTokens + completionTokens),
                    payload.path("id").asText(null)
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new LlmProviderException("The language-model request was interrupted.", exception);
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof LlmProviderException providerException) {
                throw providerException;
            }
            throw new LlmProviderException("Could not complete the language-model request.", exception);
        }
    }

    private String outputText(JsonNode payload) {
        List<String> parts = new ArrayList<>();
        for (JsonNode output : payload.path("output")) {
            for (JsonNode content : output.path("content")) {
                if ("output_text".equals(content.path("type").asText())) {
                    parts.add(content.path("text").asText());
                }
            }
        }
        return String.join("\n", parts).trim();
    }

    @Override
    public boolean isAvailable() {
        return !apiKey.isBlank();
    }

    @Override
    public String modelName() {
        return isAvailable() ? model : "local-demo";
    }
}
