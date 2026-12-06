package com.jobhunter.job.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Retenção das vagas globais.
 *
 * @param enabled       liga/desliga a limpeza automática
 * @param maxAgeDays    idade máxima (em dias) desde a publicação da vaga (ou da primeira coleta)
 * @param keepFavorites quando true, vagas favoritadas por qualquer usuário nunca são removidas
 */
@ConfigurationProperties(prefix = "job-hunter.retention")
public record JobRetentionProperties(
        Boolean enabled,
        Integer maxAgeDays,
        Boolean keepFavorites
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
    }

    /** Vaga recente o bastante para ser guardada. */
    public boolean isRecent(java.time.Instant publishedOrFirstSeen) {
        return publishedOrFirstSeen == null
                || !publishedOrFirstSeen.isBefore(java.time.Instant.now().minus(java.time.Duration.ofDays(maxAgeDays)));
    }
}