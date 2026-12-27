package com.jobhunter.job.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.time.Instant;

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

    public boolean isRecent(Instant publishedOrFirstSeen) {
        return publishedOrFirstSeen == null
                || !publishedOrFirstSeen.isBefore(Instant.now().minus(Duration.ofDays(maxAgeDays)));
    }
}