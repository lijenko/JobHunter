package com.jobhunter.ai.application;

import com.fasterxml.jackson.databind.JsonNode;

public interface LlmClient {
    record Request(String systemPrompt, String userPrompt, String schemaName, JsonNode schema, int maxOutputTokens) {
    }

    record Response(String content, String model, Integer inputTokens, Integer outputTokens) {
    }

    Response complete(Request request);
}
