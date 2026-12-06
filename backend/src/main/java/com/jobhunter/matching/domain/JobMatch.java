package com.jobhunter.matching.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Histórico de avaliações de uma vaga: um registro por mudança de resultado
 * (perfil, regras de scoring ou conteúdo da vaga). {@code breakdown} guarda o
 * resultado completo em JSON (critérios, evidências, riscos, incertezas).
 */
@Entity
@Table(name = "job_matches")
public class JobMatch {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID jobId;

    /** Usuário dono da avaliação (perfil e regras dele). */
    private UUID userId;

    @Column(nullable = false)
    private int profileVersion;

    @Column(nullable = false, length = 20)
    private String scoringVersion;

    @Column(nullable = false)
    private int totalScore;

    private Integer devsecopsScore;

    @Column(length = 40)
    private String careerTrack;

    @Column(length = 20)
    private String opportunityType;

    @Column(nullable = false, length = 64)
    private String resultHash;

    @Column(nullable = false, length = 30000)
    private String breakdown;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected JobMatch() {
    }

    public JobMatch(UUID userId, UUID jobId, int profileVersion, String scoringVersion, int totalScore, Integer devsecopsScore,
                    String careerTrack, String opportunityType, String resultHash, String breakdown) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.jobId = jobId;
        this.profileVersion = profileVersion;
        this.scoringVersion = scoringVersion;
        this.totalScore = totalScore;
        this.devsecopsScore = devsecopsScore;
        this.careerTrack = careerTrack;
        this.opportunityType = opportunityType;
        this.resultHash = resultHash;
        this.breakdown = breakdown.length() > 30000 ? breakdown.substring(0, 30000) : breakdown;
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public UUID getUserId() { return userId; }
    public int getProfileVersion() { return profileVersion; }
    public String getScoringVersion() { return scoringVersion; }
    public int getTotalScore() { return totalScore; }
    public Integer getDevsecopsScore() { return devsecopsScore; }
    public String getCareerTrack() { return careerTrack; }
    public String getOpportunityType() { return opportunityType; }
    public String getResultHash() { return resultHash; }
    public String getBreakdown() { return breakdown; }
    public Instant getCreatedAt() { return createdAt; }
}
