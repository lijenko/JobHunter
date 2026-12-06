package com.jobhunter.collection.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CollectionResult(
        UUID sourceId,
        Instant startedAt,
        Instant finishedAt,
        List<ExternalJob> jobs,
        boolean success,
        String errorCode,
        String errorMessage
) {

    /** O site respondeu 429 (limite de requisições): a fonte é adiada para depois da pausa, sem contar falha. */
    public static final String RATE_LIMITED = "RATE_LIMITED";

    public static CollectionResult success(UUID sourceId, Instant startedAt, List<ExternalJob> jobs) {
        return new CollectionResult(sourceId, startedAt, Instant.now(), jobs, true, null, null);
    }

    public static CollectionResult failure(UUID sourceId, Instant startedAt, String errorCode, String errorMessage) {
        return new CollectionResult(sourceId, startedAt, Instant.now(), List.of(), false, errorCode, errorMessage);
    }
}

