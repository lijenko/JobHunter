package com.jobhunter.collection.domain;

import java.time.Instant;

/**
 * Modelo intermediário: representação de uma vaga externa antes da normalização.
 * O campo companyName é usado por agregadores (Gupy, LinkedIn, Vagas.com),
 * onde cada anúncio pertence a uma empresa diferente.
 */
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

