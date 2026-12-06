package com.jobhunter.ai.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.domain.AiAnalysis;
import com.jobhunter.ai.infrastructure.AiAnalysisRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Porta única para chamar a IA: reaproveita respostas já obtidas (cache por hash da entrada), respeita o
 * orçamento diário de tokens, valida a saída e registra cada chamada (custo e erros) em {@code ai_analyses}.
 */
@Service
public class AiGateway {

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private final AiProperties properties;
    private final LlmClient llm;
    private final AiAnalysisRepository analyses;
    private final ObjectMapper json;

    public AiGateway(AiProperties properties, LlmClient llm, AiAnalysisRepository analyses, ObjectMapper json) {
        this.properties = properties;
        this.llm = llm;
        this.analyses = analyses;
        this.json = json;
    }

    public record Call(String type, String promptVersion, String inputHash, UUID jobId, UUID userId,
                       LlmClient.Request request) {
    }

    public record Result(JsonNode output, boolean cached, String model) {
    }

    public record Usage(boolean enabled, String model, long dailyTokenBudget, long tokensToday, long inputTokensToday,
                        long outputTokensToday, double estimatedCostTodayUsd, long successesToday, long failuresToday) {
    }

    public boolean enabled() {
        return properties.usable();
    }

    public AiProperties properties() {
        return properties;
    }

    /**
     * Executa (ou reaproveita) uma chamada. {@code validator} recebe o JSON do modelo e devolve a versão
     * validada/limpa; se lançar {@link AiException}, a chamada fica registrada como falha (o custo conta).
     */
    public Result run(Call call, UnaryOperator<JsonNode> validator) {
        var cached = analyses.findFirstByInputHashAndStatusOrderByCreatedAtDesc(call.inputHash(), AiAnalysis.SUCCESS);
        if (cached.isPresent()) {
            try {
                return new Result(json.readTree(cached.get().getOutput()), true, cached.get().getModel());
            } catch (Exception e) {
                log.warn("Cache de IA ilegível ({}); chamando de novo", call.inputHash());
            }
        }
        if (!properties.usable()) {
            throw new AiException(AiException.Kind.UNAVAILABLE, "IA desligada ou sem chave (AI_ENABLED / AI_API_KEY)");
        }
        long used = tokensToday();
        if (used >= properties.dailyTokenBudget()) {
            throw new AiException(AiException.Kind.BUDGET_EXCEEDED, "Orçamento diário de IA atingido (" + used + " de "
                    + properties.dailyTokenBudget() + " tokens). Volta amanhã ou aumente AI_DAILY_TOKEN_BUDGET.");
        }

        AiAnalysis record = new AiAnalysis(call.type(), call.promptVersion(), properties.model(), call.inputHash(),
                call.jobId(), call.userId());
        LlmClient.Response response;
        try {
            response = llm.complete(call.request());
        } catch (AiException e) {
            analyses.save(record.failed(e.getMessage(), null, null));
            throw e;
        }
        try {
            JsonNode validated = validator.apply(json.readTree(response.content()));
            analyses.save(record.succeeded(json.writeValueAsString(validated), response.model(),
                    response.inputTokens(), response.outputTokens()));
            return new Result(validated, false, response.model());
        } catch (AiException e) {
            analyses.save(record.failed(e.getMessage(), response.inputTokens(), response.outputTokens()));
            throw e;
        } catch (Exception e) {
            analyses.save(record.failed("Resposta fora do formato: " + e.getMessage(), response.inputTokens(),
                    response.outputTokens()));
            throw new AiException(AiException.Kind.INVALID_OUTPUT, "Resposta da IA fora do formato esperado", e);
        }
    }

    /** Tokens gastos hoje (fuso de Brasília), somando todas as chamadas, inclusive as que falharam. */
    public long tokensToday() {
        Instant since = startOfToday();
        return analyses.inputTokensSince(since) + analyses.outputTokensSince(since);
    }

    public Usage usage() {
        Instant since = startOfToday();
        long in = analyses.inputTokensSince(since);
        long out = analyses.outputTokensSince(since);
        return new Usage(properties.usable(), properties.model(), properties.dailyTokenBudget(), in + out, in, out,
                Math.round(properties.costUsd(in, out) * 10000) / 10000.0,
                analyses.countByCreatedAtGreaterThanEqualAndStatus(since, AiAnalysis.SUCCESS),
                analyses.countByCreatedAtGreaterThanEqualAndStatus(since, AiAnalysis.FAILED));
    }

    private static Instant startOfToday() {
        return LocalDate.now(ZONE).atStartOfDay(ZONE).toInstant();
    }
}
