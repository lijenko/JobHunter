package com.jobhunter.job.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Política de retenção de vagas.
 *
 * @param enabled       liga/desliga a limpeza automática
 * @param maxAgeDays    idade máxima (em dias) desde a publicação da vaga
 * @param keepFavorites quando true, vagas favoritadas nunca são removidas
 * @param minScore      score mínimo para manter a vaga visível
 * @param archiveLowScore quando true, vagas abaixo do score mínimo são arquivadas (e podem ser reavaliadas);
 *                        quando false, são removidas (e nem são gravadas na coleta)
 */
@ConfigurationProperties(prefix = "job-hunter.retention")
public record JobRetentionProperties(
        Boolean enabled,
        Integer maxAgeDays,
        Boolean keepFavorites,
        Integer minScore,
        Boolean archiveLowScore
) {

    public JobRetentionProperties {
        if (enabled == null) {
            enabled = true;
        }
        if (maxAgeDays == null || maxAgeDays < 1) {
            maxAgeDays = 30;
        }
        if (keepFavorites == null) {
            keepFavorites = true;
        }
        if (minScore == null) {
            minScore = 60;
        }
        if (archiveLowScore == null) {
            archiveLowScore = true;
        }
    }

    /** Vaga recente o bastante para ser mantida (independente do score). */
    public boolean isRecent(java.time.Instant publishedOrFirstSeen) {
        return publishedOrFirstSeen == null
                || !publishedOrFirstSeen.isBefore(java.time.Instant.now().minus(java.time.Duration.ofDays(maxAgeDays)));
    }

    /** Indica se uma vaga com esse score/data deve ser mantida pela política de retenção. */
    public boolean shouldKeep(Integer score, java.time.Instant publishedOrFirstSeen) {
        if (score == null || score < minScore) {
            return false;
        }
        return publishedOrFirstSeen == null
                || !publishedOrFirstSeen.isBefore(java.time.Instant.now().minus(java.time.Duration.ofDays(maxAgeDays)));
    }
}

