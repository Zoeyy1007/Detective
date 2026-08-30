package com.example.detective.llm;

public interface LlmClient {
    LlmResponse generate(LlmRequest request);

    boolean isAvailable();

    String modelName();
}
