package com.jobhunter.feedback.application;

import com.jobhunter.feedback.domain.UserFeedback;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** DTOs do feedback e das métricas de qualidade do ranking. */
public final class FeedbackDtos {

    private FeedbackDtos() {
    }

    public record LabelRequest(
            @NotNull UserFeedback.Label label,
            UserFeedback.Reason reason,
            @Size(max = 1000) String freeText
    ) {
    }

    public record FeedbackView(UUID jobId, UserFeedback.Label label, UserFeedback.Reason reason, String reasonLabel,
                               String freeText, String jobTitle, String companyName, Integer scoreAtLabel,
                               boolean visibleAtLabel, Integer currentScore, Boolean currentlyVisible,
                               boolean jobStillStored, Instant updatedAt) {
    }

    public record LabeledJob(UUID jobId, String title, String company, int score, UserFeedback.Label label,
                             UserFeedback.Reason reason) {
    }

    /**
     * Qualidade do ranking atual sobre as vagas que o usuário rotulou.
     *
     * @param precisionAt5        fração de relevantes entre as 5 maiores notas (null se houver menos de 5 rótulos)
     * @param pairwiseAccuracy    fração dos pares (relevante, irrelevante) em que a relevante tem nota maior
     *                            (empate conta meio) — mais estável que Precision@k com poucos rótulos
     * @param relevantHidden      relevantes que as regras atuais escondem (falsos negativos)
     * @param irrelevantVisible   irrelevantes que aparecem (falsos positivos)
     * @param stale               rótulos cuja vaga já foi removida (avaliados com a nota do momento do rótulo)
     */
    public record RankingQuality(
            String scoringVersion,
            int labeled,
            int relevant,
            int irrelevant,
            int stale,
            Double precisionAt5,
            Double precisionAt10,
            Double precisionAt20,
            Double pairwiseAccuracy,
            Double meanScoreRelevant,
            Double meanScoreIrrelevant,
            Map<UserFeedback.Reason, Integer> rejectionsByReason,
            List<LabeledJob> relevantHidden,
            List<LabeledJob> irrelevantVisible,
            List<LabeledJob> top10,
            int targetLabels
    ) {
    }
}
