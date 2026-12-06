package com.jobhunter.ai.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Camada de IA (job-hunter.ai). Qualquer API compatível com a Chat Completions da OpenAI.
 * A chave vem do ambiente (AI_API_KEY) e nunca é registrada em logs.
 */
@ConfigurationProperties(prefix = "job-hunter.ai")
public record AiProperties(
        Boolean enabled,
        String baseUrl,
        String apiKey,
        String model,
        Integer timeoutSeconds,
        Integer maxInputChars,
        Integer maxOutputTokens,
        Integer dailyTokenBudget,
        Boolean autoAnalyze,
        Integer autoAnalyzeMinScore,
        Integer autoAnalyzeMaxPerRun,
        Double priceInputPerMillion,
        Double priceOutputPerMillion
) {

    public AiProperties {
        if (enabled == null) enabled = false;
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://api.openai.com/v1";
        if (model == null || model.isBlank()) model = "gpt-4o-mini";
        if (timeoutSeconds == null || timeoutSeconds < 5) timeoutSeconds = 90;
        if (maxInputChars == null || maxInputChars < 1000) maxInputChars = 12000;
        if (maxOutputTokens == null || maxOutputTokens < 200) maxOutputTokens = 1500;
        if (dailyTokenBudget == null || dailyTokenBudget < 0) dailyTokenBudget = 1_000_000;
        if (autoAnalyze == null) autoAnalyze = true;
        if (autoAnalyzeMinScore == null) autoAnalyzeMinScore = 40;
        if (autoAnalyzeMaxPerRun == null || autoAnalyzeMaxPerRun < 0) autoAnalyzeMaxPerRun = 10;
        if (priceInputPerMillion == null || priceInputPerMillion < 0) priceInputPerMillion = 0.15;
        if (priceOutputPerMillion == null || priceOutputPerMillion < 0) priceOutputPerMillion = 0.60;
    }

    /** Ligada e com chave configurada. */
    public boolean usable() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    /** Custo estimado em dólares para uma quantidade de tokens (preços configuráveis por milhão). */
    public double costUsd(long inputTokens, long outputTokens) {
        return inputTokens / 1_000_000.0 * priceInputPerMillion + outputTokens / 1_000_000.0 * priceOutputPerMillion;
    }

    /** Sem a chave, para respostas da API e logs. */
    @Override
    public String toString() {
        return "AiProperties[enabled=" + enabled + ", baseUrl=" + baseUrl + ", model=" + model
                + ", apiKey=" + (apiKey == null || apiKey.isBlank() ? "(vazia)" : "(definida)") + "]";
    }
}