package com.jobhunter.tracking.application;

import com.jobhunter.tracking.domain.ApplicationEvent;
import com.jobhunter.tracking.domain.ApplicationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTOs da API de candidaturas. */
public final class ApplicationDtos {

    private ApplicationDtos() {
    }

    /** Candidatura registrada manualmente (vaga que não foi coletada). */
    public record ManualApplicationRequest(
            @NotBlank @Size(max = 150) String companyName,
            @NotBlank @Size(max = 300) String jobTitle,
            @Size(max = 2000) String applyUrl,
            ApplicationStatus status,
            @Size(max = 5000) String notes
    ) {
    }

    public record FromJobRequest(
            ApplicationStatus status,
            @Size(max = 5000) String notes
    ) {
    }

    /** Campos editáveis (substituição completa: null limpa o campo). */
    public record ApplicationUpdate(
            @Min(0) @Max(1_000_000) Integer salaryExpectation,
            @Min(0) @Max(1_000_000) Integer negotiatedSalary,
            @Size(max = 150) String recruiterName,
            @Size(max = 300) String recruiterContact,
            @Size(max = 500) String nextStep,
            Instant nextStepAt,
            Instant appliedAt,
            @Size(max = 10000) String notes,
            @Size(max = 5000) String feedback
    ) {
    }

    public record StatusChange(
            @NotNull ApplicationStatus status,
            @Size(max = 2000) String note
    ) {
    }

    public record NoteRequest(@NotBlank @Size(max = 5000) String text) {
    }

    public record ApplicationView(
            UUID id,
            UUID jobId,
            String companyName,
            String jobTitle,
            String applyUrl,
            ApplicationStatus status,
            String statusLabel,
            Instant appliedAt,
            Integer salaryExpectation,
            Integer negotiatedSalary,
            String recruiterName,
            String recruiterContact,
            String nextStep,
            Instant nextStepAt,
            String notes,
            String feedback,
            Integer jobMatchScore,
            String jobStatus,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record BoardColumn(ApplicationStatus status, String label, List<ApplicationView> applications) {
    }

    public record StatusOption(ApplicationStatus status, String label, boolean interview, boolean active) {
    }

    public record EventView(UUID id, ApplicationEvent.Type type, ApplicationStatus fromStatus,
                            ApplicationStatus toStatus, String description, Instant occurredAt) {
        public static EventView of(ApplicationEvent e) {
            return new EventView(e.getId(), e.getType(), e.getFromStatus(), e.getToStatus(), e.getDescription(),
                    e.getOccurredAt());
        }
    }
}
