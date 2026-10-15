package com.jobhunter.ai.application;

import com.fasterxml.jackson.databind.JsonNode;

/** Provedor de LLM (desacoplado: OpenAI, Azure OpenAI, Ollama... via API compatível). */
public interface LlmClient {

    /**
     * @param schemaName nome do formato estruturado
     * @param schema     JSON Schema que a resposta deve seguir
     */
    record Request(String systemPrompt, String userPrompt, String schemaName, JsonNode schema, int maxOutputTokens) {
    }

    record Response(String content, String model, Integer inputTokens, Integer outputTokens) {
    }

    Response complete(Request request);
}
