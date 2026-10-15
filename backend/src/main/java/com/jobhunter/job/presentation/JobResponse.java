package com.jobhunter.job.presentation;

import com.jobhunter.job.domain.Job;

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
        Integer devsecopsScore,
        String careerTrack,
        String opportunityType,
        String salaryInfo,
        Integer salaryMin,
        Integer salaryMax,
        String contractType,
        String contractInfo,
        String benefits,
        String applyUrl,
        String sourceUrl,
        String status,
        boolean favorite,
        boolean urgent,
        boolean archived,
        boolean discarded,
        String hiddenReason,
        Instant firstSeenAt,
        Instant lastSeenAt,
        Instant publishedAt,
        Instant closedAt
) {

    public static JobResponse of(Job job, String companyName) {
        return new JobResponse(
                job.getId(),
                companyName,
                job.getTitle(),
                job.getSeniority() != null ? job.getSeniority().name() : null,
                job.getLocation(),
                job.getWorkMode() != null ? job.getWorkMode().name() : null,
                job.getMatchScore(),
                job.getDevsecopsScore(),
                job.getCareerTrack(),
                job.getOpportunityType(),
                job.getSalaryInfo(),
                job.getSalaryMin(),
                job.getSalaryMax(),
                job.getContractType(),
                job.getContractInfo(),
                job.getBenefits(),
                job.getApplyUrl(),
                job.getSourceUrl(),
                job.getStatus().name(),
                job.isFavorite(),
                job.isUrgent(),
                job.isArchived(),
                job.isDiscarded(),
                job.getHiddenReason(),
                job.getFirstSeenAt(),
                job.getLastSeenAt(),
                job.getPublishedAt(),
                job.getClosedAt()
        );
    }
}