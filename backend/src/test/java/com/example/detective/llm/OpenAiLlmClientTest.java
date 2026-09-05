package com.example.detective.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.config.LlmProperties;
import com.example.detective.exception.LlmProviderException;
import com.example.detective.exception.InvalidModelResponseException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenAiLlmClientTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void sendsCacheIdentityReasoningAndMetadata() {
        OpenAiLlmClient client = client();
        LlmRequest request = request();

        Map<String, Object> body = client.requestBody(request);

        assertThat(body)
                .containsEntry("prompt_cache_key", "cache-key")
                .containsEntry("safety_identifier", "safety-id")
                .containsEntry("metadata", Map.of("prompt_version", "dialogue-v1"))
                .containsEntry("reasoning", Map.of("effort", "medium"));
        assertThat(body).doesNotContainKey("previous_response_id");
    }

    @Test
    void parsesCachedAndCacheWriteTokenDetails() throws Exception {
        OpenAiLlmClient client = client();
        String payload = """
                {
                  "id": "resp_1",
                  "model": "gpt-5.6-luna",
                  "output": [{"content": [{"type": "output_text", "text": "answer"}]}],
                  "usage": {
                    "input_tokens": 120,
                    "input_tokens_details": {"cached_tokens": 80, "cache_write_tokens": 24},
                    "output_tokens": 10,
                    "total_tokens": 130
                  }
                }
                """;

        LlmResponse response = client.parseSuccessfulResponse(json.readTree(payload), request());

        assertThat(response.promptTokens()).isEqualTo(120);
        assertThat(response.cachedInputTokens()).isEqualTo(80);
        assertThat(response.cacheWriteTokens()).isEqualTo(24);
        assertThat(response.totalTokens()).isEqualTo(130);
    }

    @Test
    void sendsAndParsesTheCompleteHttpContract() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        server = server(exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, """
                    {
                      "id": "resp_http_1",
                      "model": "gpt-test",
                      "output": [{"content": [{"type": "output_text", "text": "{\\\"reply\\\":\\\"answer\\\"}"}]}],
                      "usage": {
                        "input_tokens": 20,
                        "input_tokens_details": {"cached_tokens": 12, "cache_write_tokens": 4},
                        "output_tokens": 5,
                        "total_tokens": 25
                      }
                    }
                    """);
        });

        LlmResponse response = client(server).generate(request(Map.of(
                "type", "object",
                "properties", Map.of("reply", Map.of("type", "string")),
                "required", List.of("reply"),
                "additionalProperties", false
        )));

        JsonNode body = json.readTree(requestBody.get());
        assertThat(authorization.get()).isEqualTo("Bearer test-key");
        assertThat(body.path("store").asBoolean()).isFalse();
        assertThat(body.path("instructions").asText()).isEqualTo("policy");
        assertThat(body.path("input").get(0).path("content").asText()).isEqualTo("question");
        assertThat(body.path("prompt_cache_key").asText()).isEqualTo("cache-key");
        assertThat(body.path("safety_identifier").asText()).isEqualTo("safety-id");
        assertThat(body.path("reasoning").path("effort").asText()).isEqualTo("medium");
        assertThat(body.path("text").path("format").path("strict").asBoolean()).isTrue();
        assertThat(body.path("text").path("format").path("schema").path("required").get(0).asText())
                .isEqualTo("reply");
        assertThat(response.structuredOutput()).containsEntry("reply", "answer");
        assertThat(response.cachedInputTokens()).isEqualTo(12);
        assertThat(response.cacheWriteTokens()).isEqualTo(4);
        assertThat(response.responseId()).isEqualTo("resp_http_1");
    }

    @Test
    void exposesProviderErrorsWithoutReturningAResponse() throws Exception {
        server = server(exchange -> respond(exchange, 429, """
                {"error":{"message":"rate limited"}}
                """));

        assertThatThrownBy(() -> client(server).generate(request()))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("rate limited");
    }

    @Test
    void rejectsSuccessfulResponsesWithoutTextOutput() throws Exception {
        server = server(exchange -> respond(exchange, 200, """
                {"id":"resp_empty","output":[],"usage":{}}
                """));

        assertThatThrownBy(() -> client(server).generate(request()))
                .isInstanceOf(InvalidModelResponseException.class)
                .hasMessageContaining("no text output");
    }

    @Test
    void classifiesMalformedStructuredOutputAsInvalidModelOutput() throws Exception {
        String payload = """
                {
                  "id":"resp_invalid",
                  "output":[{"content":[{"type":"output_text","text":"not-json"}]}],
                  "usage":{}
                }
                """;

        assertThatThrownBy(() -> client().parseSuccessfulResponse(
                json.readTree(payload), request(Map.of("type", "object"))
        ))
                .isInstanceOf(InvalidModelResponseException.class)
                .hasMessage("The language-model provider returned invalid structured output.");
    }

    private OpenAiLlmClient client() {
        LlmProperties properties = new LlmProperties();
        properties.setApiKey("test-key");
        return new OpenAiLlmClient(properties);
    }

    private OpenAiLlmClient client(HttpServer server) {
        LlmProperties properties = new LlmProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setModel("gpt-test");
        return new OpenAiLlmClient(properties);
    }

    private LlmRequest request() {
        return request(Map.of());
    }

    private LlmRequest request(Map<String, Object> schema) {
        return new LlmRequest(
                "policy", List.of(new LlmMessage("user", "question")), 100,
                "reply", schema, "cache-key", "safety-id", "medium", "dialogue-v1",
                Map.of("prompt_version", "dialogue-v1")
        );
    }

    private HttpServer server(ExchangeHandler handler) throws IOException {
        HttpServer created = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        created.createContext("/responses", exchange -> handler.handle(exchange));
        created.start();
        return created;
    }

    private void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, payload.length);
        exchange.getResponseBody().write(payload);
        exchange.close();
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(com.sun.net.httpserver.HttpExchange exchange) throws IOException;
    }
}
