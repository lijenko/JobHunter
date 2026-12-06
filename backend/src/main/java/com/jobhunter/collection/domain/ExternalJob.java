package com.jobhunter.collection.domain;

import java.time.Instant;

public record ExternalJob(
        String externalId,
        String title,
        String description,
        String location,
        String applyUrl,
        String sourceUrl,
        Instant publishedAt,
        String companyName
) {
    public ExternalJob(String externalId, String title, String description, String location,
                       String applyUrl, String sourceUrl, Instant publishedAt) {
        this(externalId, title, description, location, applyUrl, sourceUrl, publishedAt, null);
    }
}

