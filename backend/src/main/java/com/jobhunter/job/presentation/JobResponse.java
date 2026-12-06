package com.jobhunter.job.presentation;

import com.jobhunter.job.domain.Job;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;

import java.time.Instant;
import java.util.UUID;

/**
 * Vaga vista por um usuário: atributos globais + avaliação dele ({@code matchScore}, {@code devsecopsScore},
 * {@code urgent}, {@code archived} = oculta pelas regras dele, {@code hiddenReason}) + estado dele
 * ({@code favorite}, {@code discarded}). Sem avaliação materializada, a vaga não passou no pré-filtro dele.
 */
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
        Instant closedAt,
        Instant seenAt,
        Instant applyClickedAt,
        /** Faixa estimada por vagas comparáveis quando a vaga não divulga salário (nula se indisponível). */
        String salaryEstimate
) {

    public static JobResponse of(Job job, String companyName, UserJobMatch match, UserJobState state) {
        return of(job, companyName, match, state, null, null);
    }

    /** @param unmatchedReason motivo das regras do usuário para uma vaga que ele não chegou a avaliar */
    public static JobResponse of(Job job, String companyName, UserJobMatch match, UserJobState state,
                                 String unmatchedReason, String salaryEstimate) {
        boolean evaluated = match != null;
        return new JobResponse(
                job.getId(),
                companyName,
                job.getTitle(),
                job.getSeniority() != null ? job.getSeniority().name() : null,
                job.getLocation(),
                job.getWorkMode() != null ? job.getWorkMode().name() : null,
                evaluated ? match.getScore() : null,
                evaluated ? match.getDevsecopsScore() : null,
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
                state != null && state.isFavorite(),
                evaluated && match.isUrgent(),
                !evaluated || !match.isVisible(),
                state != null && state.isDiscarded(),
                evaluated ? match.getHiddenReason()
                        : (unmatchedReason != null && !unmatchedReason.isBlank() ? unmatchedReason : "Fora das suas configurações"),
                job.getFirstSeenAt(),
                job.getLastSeenAt(),
                job.getPublishedAt(),
                job.getClosedAt(),
                state != null ? state.getSeenAt() : null,
                state != null ? state.getApplyClickedAt() : null,
                salaryEstimate
        );
    }
}