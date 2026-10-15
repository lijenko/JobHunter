package com.jobhunter.profile.application;

import com.jobhunter.profile.domain.DataOrigin;
import com.jobhunter.profile.domain.Skill;
import com.jobhunter.profile.domain.SkillProficiency;
import com.jobhunter.profile.domain.WorkExperience;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** DTOs da API de perfil. */
public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record ProfileUpdate(
            @Size(max = 150) String fullName,
            @Size(max = 300) String headline,
            @Size(max = 5000) String summary,
            @Size(max = 1000) String careerGoal,
            @Size(max = 60) List<@Size(max = 100) String> targetRoles,
            @Size(max = 30) List<@Size(max = 100) String> preferredLocations,
            @Size(max = 100) String acceptedWorkModes,
            @Min(0) @Max(1_000_000) Integer minSalary,
            Boolean acceptInternational,
            @Size(max = 500) String languages
    ) {
    }

    public record SkillRequest(
            @NotBlank @Size(max = 100) String name,
            SkillProficiency proficiency,
            @Min(0) @Max(60) Integer yearsExperience,
            @Size(max = 500) String evidence
    ) {
    }

    public record BulkSkillRequest(
            @NotEmpty @Size(max = 100) List<@NotBlank @Size(max = 100) String> names,
            SkillProficiency proficiency,
            DataOrigin source
    ) {
    }

    public record ExperienceRequest(
            @NotBlank @Size(max = 150) String company,
            @NotBlank @Size(max = 150) String title,
            LocalDate startDate,
            LocalDate endDate,
            boolean currentJob,
            @Size(max = 5000) String description
    ) {
    }

    public record ResumeView(UUID id, String fileName, String contentType, long sizeBytes, int textLength,
                             Instant uploadedAt) {
    }

    public record ProfileView(
            UUID id,
            String fullName,
            String headline,
            String summary,
            String careerGoal,
            List<String> targetRoles,
            List<String> preferredLocations,
            String acceptedWorkModes,
            Integer minSalary,
            boolean acceptInternational,
            String languages,
            int version,
            Instant updatedAt,
            List<Skill> skills,
            List<WorkExperience> experiences,
            List<ResumeView> resumes
    ) {
    }

    public record DetectedSkill(String name, String evidence, boolean alreadyInProfile) {
    }

    public record ResumeImportResult(UUID resumeId, String fileName, int textLength, String preview,
                                     List<DetectedSkill> detectedSkills) {
    }
}
