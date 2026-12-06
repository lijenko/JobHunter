package com.jobhunter.feedback.application;

import com.jobhunter.feedback.domain.UserFeedback;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
