package com.example.detective.llm;

import com.example.detective.config.LlmProperties;
import com.example.detective.exception.InvalidModelResponseException;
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

    public OpenAiLlmClient(LlmProperties properties) {
        this.apiKey = properties.getApiKey() == null ? "" : properties.getApiKey().trim();
        this.baseUrl = properties.getBaseUrl().replaceAll("/+$", "");
        this.model = properties.getModel();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    }

    @Override
    public LlmResponse generate(LlmRequest request) {
        if (!isAvailable()) {
            throw new LlmProviderException("No language-model API key is configured on the Java backend.");
        }
        Map<String, Object> body = requestBody(request);

        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(baseUrl + "/responses"))
                    .timeout(Duration.ofSeconds(90))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            JsonNode payload;
            try {
                payload = json.readTree(response.body());
            } catch (RuntimeException exception) {
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    throw new InvalidModelResponseException(
                            "The language-model provider returned an invalid response body.", exception
                    );
                }
                throw new LlmProviderException(
                        "The language-model provider returned an unreadable error response.", exception
                );
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String message = payload.path("error").path("message").asText("Language-model provider request failed.");
                throw new LlmProviderException(message);
            }
            return parseSuccessfulResponse(payload, request);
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

    Map<String, Object> requestBody(LlmRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("instructions", request.instructions());
        body.put("input", request.input().stream().map(item -> Map.of(
                "role", item.role(), "content", item.content()
        )).toList());
        body.put("store", false);
        body.put("max_output_tokens", request.maxOutputTokens());
        body.put("reasoning", Map.of("effort", request.reasoningEffort()));
        if (request.promptCacheKey() != null && !request.promptCacheKey().isBlank()) {
            body.put("prompt_cache_key", request.promptCacheKey());
        }
        if (request.safetyIdentifier() != null && !request.safetyIdentifier().isBlank()) {
            body.put("safety_identifier", request.safetyIdentifier().substring(
                    0, Math.min(64, request.safetyIdentifier().length())
            ));
        }
        if (!request.metadata().isEmpty()) body.put("metadata", request.metadata());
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
        return body;
    }

    LlmResponse parseSuccessfulResponse(JsonNode payload, LlmRequest request) throws IOException {
        String outputText = outputText(payload);
        if (outputText.isBlank()) {
            throw new InvalidModelResponseException("The language-model provider returned no text output.");
        }
        Map<String, Object> structured;
        try {
            structured = request.outputSchema().isEmpty()
                    ? Map.of()
                    : json.readValue(outputText, new TypeReference<>() { });
        } catch (RuntimeException exception) {
            throw new InvalidModelResponseException(
                    "The language-model provider returned invalid structured output.", exception
            );
        }
        JsonNode usage = payload.path("usage");
        JsonNode inputDetails = usage.path("input_tokens_details");
        int promptTokens = usage.path("input_tokens").asInt(0);
        int completionTokens = usage.path("output_tokens").asInt(0);
        return new LlmResponse(
                outputText,
                structured,
                payload.path("model").asText(model),
                promptTokens,
                completionTokens,
                usage.path("total_tokens").asInt(promptTokens + completionTokens),
                inputDetails.path("cached_tokens").asInt(0),
                inputDetails.path("cache_write_tokens").asInt(0),
                payload.path("id").asText(null)
        );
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
