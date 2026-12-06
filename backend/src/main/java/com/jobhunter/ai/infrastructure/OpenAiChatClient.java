package com.jobhunter.ai.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobhunter.ai.application.AiException;
import com.jobhunter.ai.application.AiProperties;
import com.jobhunter.ai.application.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Cliente da API Chat Completions (OpenAI e compatíveis), com saída estruturada por JSON Schema
 * ({@code response_format: json_schema, strict}). A chave só vai no cabeçalho Authorization e nunca
 * aparece em logs ou mensagens de erro.
 */
@Component
public class OpenAiChatClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiChatClient.class);
    private static final int MAX_ATTEMPTS = 2;

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpenAiChatClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    @Override
    public Response complete(Request request) {
        if (!properties.usable()) {
            throw new AiException(AiException.Kind.UNAVAILABLE, "IA desligada ou sem chave (AI_ENABLED / AI_API_KEY)");
        }
        String body = requestBody(request);
        HttpRequest httpRequest = HttpRequest.newBuilder(endpoint())
                .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                .header("Authorization", "Bearer " + properties.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        AiException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    return parse(response.body());
                }
                last = new AiException(AiException.Kind.PROVIDER_ERROR, describe(status, response.body()));
                if (status != 429 && status < 500) {
                    throw last;
                }
                log.warn("IA: tentativa {} falhou com HTTP {}", attempt, status);
            } catch (IOException e) {
                last = new AiException(AiException.Kind.PROVIDER_ERROR, "Falha de comunicação com o provedor de IA: "
                        + e.getClass().getSimpleName(), e);
                log.warn("IA: tentativa {} falhou: {}", attempt, e.getClass().getSimpleName());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AiException(AiException.Kind.PROVIDER_ERROR, "Chamada à IA interrompida", e);
            }
            if (attempt < MAX_ATTEMPTS) {
                sleep(2000);
            }
        }
        throw last;
    }

    private URI endpoint() {
        String base = properties.baseUrl().endsWith("/") ? properties.baseUrl().substring(0, properties.baseUrl().length() - 1)
                : properties.baseUrl();
        return URI.create(base + "/chat/completions");
    }

    String requestBody(Request request) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", properties.model());
        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", request.systemPrompt());
        messages.addObject().put("role", "user").put("content", request.userPrompt());
        root.put("max_completion_tokens", request.maxOutputTokens());
        ObjectNode format = root.putObject("response_format");
        format.put("type", "json_schema");
        ObjectNode jsonSchema = format.putObject("json_schema");
        jsonSchema.put("name", request.schemaName());
        jsonSchema.put("strict", true);
        jsonSchema.set("schema", request.schema());
        try {
            return objectMapper.writeValueAsString(root);
        } catch (IOException e) {
            throw new AiException(AiException.Kind.INVALID_OUTPUT, "Falha ao montar a requisição", e);
        }
    }

    private Response parse(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode choice = root.path("choices").path(0);
            JsonNode message = choice.path("message");
            String refusal = message.path("refusal").asText(null);
            if (refusal != null && !refusal.isBlank()) {
                throw new AiException(AiException.Kind.PROVIDER_ERROR, "O modelo recusou a análise: " + refusal);
            }
            if ("length".equals(choice.path("finish_reason").asText())) {
                throw new AiException(AiException.Kind.INVALID_OUTPUT,
                        "Resposta cortada pelo limite de tokens (aumente job-hunter.ai.max-output-tokens)");
            }
            String content = message.path("content").asText(null);
            if (content == null || content.isBlank()) {
                throw new AiException(AiException.Kind.INVALID_OUTPUT, "Resposta vazia do provedor de IA");
            }
            JsonNode usage = root.path("usage");
            return new Response(content,
                    root.path("model").asText(properties.model()),
                    usage.has("prompt_tokens") ? usage.path("prompt_tokens").asInt() : null,
                    usage.has("completion_tokens") ? usage.path("completion_tokens").asInt() : null);
        } catch (IOException e) {
            throw new AiException(AiException.Kind.INVALID_OUTPUT, "Resposta do provedor não é JSON válido", e);
        }
    }

    /** Mensagem de erro do provedor, sem ecoar dados sensíveis. */
    private String describe(int status, String body) {
        String detail = null;
        try {
            detail = objectMapper.readTree(body).path("error").path("message").asText(null);
        } catch (Exception ignored) {
        }
        String prefix = switch (status) {
            case 401, 403 -> "Chave de API inválida ou sem permissão";
            case 404 -> "Modelo ou endpoint não encontrado (confira AI_MODEL / AI_BASE_URL)";
            case 429 -> "Limite de uso ou cota do provedor atingido";
            default -> "Provedor de IA respondeu HTTP " + status;
        };
        if (detail == null || detail.isBlank() || status == 401) {
            return prefix;
        }
        return prefix + ": " + (detail.length() > 300 ? detail.substring(0, 300) : detail);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
