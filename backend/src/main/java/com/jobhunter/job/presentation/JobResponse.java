package com.jobhunter.job.presentation;

import java.time.Instant;
import java.util.UUID;

public record JobResponse(
        UUID id,
        String company,
        String title,
        String seniority,
        String location,
        String workMode,
        Integer matchScore,
        String salaryInfo,
        String contractInfo,
        String benefits,
        String applyUrl,
        String status,
        boolean favorite,
        boolean urgent,
        Instant firstSeenAt,
        Instant publishedAt
) {
}

