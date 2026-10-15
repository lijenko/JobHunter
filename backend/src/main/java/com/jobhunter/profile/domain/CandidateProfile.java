package com.jobhunter.profile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Perfil profissional do candidato. {@code version} é incrementada a cada mudança que afeta o
 * matching, o que dispara a reavaliação das vagas e invalida análises de IA anteriores.
 */
@Entity
@Table(name = "candidate_profiles")
public class CandidateProfile {

    @Id
    private UUID id;

    /** Dono do perfil (preparação para multiusuário). */
    private UUID userId;

    @Column(length = 150)
    private String fullName;

    @Column(length = 300)
    private String headline;

    @Column(length = 5000)
    private String summary;

    @Column(length = 1000)
    private String careerGoal;

    /** Um cargo por linha. */
    @Column(length = 4000)
    private String targetRoles;

    /** Uma localização por linha. */
    @Column(length = 2000)
    private String preferredLocations;

    /** Modelos aceitos separados por vírgula: REMOTE,HYBRID,ONSITE. */
    @Column(length = 100)
    private String acceptedWorkModes;

    private Integer minSalary;

    @Column(nullable = false)
    private boolean acceptInternational = false;

    @Column(length = 500)
    private String languages;

    @Column(nullable = false)
    private int version = 1;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected CandidateProfile() {
    }

    public CandidateProfile(String fullName) {
        this.id = UUID.randomUUID();
        this.fullName = fullName;
    }

    public void bumpVersion() {
        this.version++;
        this.updatedAt = Instant.now();
    }

    public static List<String> lines(String value) {
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split("[\\r\\n]+")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static String joinLines(List<String> values) {
        if (values == null) return null;
        return String.join("\n", values.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList());
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getFullName() { return fullName; }
    public String getHeadline() { return headline; }
    public String getSummary() { return summary; }
    public String getCareerGoal() { return careerGoal; }
    public List<String> getTargetRoles() { return lines(targetRoles); }
    public List<String> getPreferredLocations() { return lines(preferredLocations); }
    public String getAcceptedWorkModes() { return acceptedWorkModes; }
    public Integer getMinSalary() { return minSalary; }
    public boolean isAcceptInternational() { return acceptInternational; }
    public String getLanguages() { return languages; }
    public int getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setHeadline(String headline) { this.headline = headline; }
    public void setSummary(String summary) { this.summary = summary; }
    public void setCareerGoal(String careerGoal) { this.careerGoal = careerGoal; }
    public void setTargetRoles(List<String> roles) { this.targetRoles = joinLines(roles); }
    public void setPreferredLocations(List<String> locations) { this.preferredLocations = joinLines(locations); }
    public void setAcceptedWorkModes(String acceptedWorkModes) { this.acceptedWorkModes = acceptedWorkModes; }
    public void setMinSalary(Integer minSalary) { this.minSalary = minSalary; }
    public void setAcceptInternational(boolean acceptInternational) { this.acceptInternational = acceptInternational; }
    public void setLanguages(String languages) { this.languages = languages; }
}
