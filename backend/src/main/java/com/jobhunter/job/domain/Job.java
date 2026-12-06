package com.jobhunter.job.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs", indexes = {
        @Index(name = "ix_jobs_identity_hash", columnList = "identityHash"),
        @Index(name = "ix_jobs_status", columnList = "status"),
        @Index(name = "ix_jobs_first_seen_at", columnList = "firstSeenAt")
})
@org.hibernate.annotations.DynamicUpdate
public class Job {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID companyId;

    @Column(nullable = false)
    private UUID sourceId;

    @Column(length = 255)
    private String externalId;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 300)
    private String normalizedTitle;

    @Column(length = 20000)
    private String description;

    @Column(nullable = false, length = 2000)
    private String applyUrl;

    @Column(length = 2000)
    private String sourceUrl;

    @Column(length = 300)
    private String location;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(length = 30)
    private WorkMode workMode;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(length = 30)
    private Seniority seniority;

    private Instant publishedAt;

    @Column(nullable = false)
    private Instant firstSeenAt;

    @Column(nullable = false)
    private Instant lastSeenAt;

    private Instant closedAt;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private JobStatus status = JobStatus.OPEN;

    @Column(nullable = false, length = 64)
    private String identityHash;

    @Column(nullable = false, length = 64)
    private String contentHash;

    @Column(length = 200)
    private String salaryInfo;

    @Column(length = 200)
    private String contractInfo;

    @Column(length = 500)
    private String benefits;

    @Column(length = 40)
    private String careerTrack;

    @Column(length = 20)
    private String opportunityType;

    private Integer salaryMin;
    private Integer salaryMax;

    @Column(length = 20)
    private String contractType;

    @Column(length = 8000)
    private String aiInsight;

    @Column(length = 64)
    private String aiContentHash;

    private Instant aiAnalyzedAt;

    @Column(nullable = false)
    private int aiFailures;

    protected Job() {
    }

    public Job(UUID companyId, UUID sourceId, String externalId, String title, String applyUrl,
               String identityHash, String contentHash) {
        this.id = UUID.randomUUID();
        this.companyId = companyId;
        this.sourceId = sourceId;
        this.externalId = externalId;
        this.title = title;
        this.applyUrl = applyUrl;
        this.identityHash = identityHash;
        this.contentHash = contentHash;
        Instant now = Instant.now();
        this.firstSeenAt = now;
        this.lastSeenAt = now;
    }

    public void touch() {
        this.lastSeenAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public UUID getSourceId() { return sourceId; }
    public String getExternalId() { return externalId; }
    public String getTitle() { return title; }
    public String getNormalizedTitle() { return normalizedTitle; }
    public String getDescription() { return description; }
    public String getApplyUrl() { return applyUrl; }
    public String getSourceUrl() { return sourceUrl; }
    public String getLocation() { return location; }
    public WorkMode getWorkMode() { return workMode; }
    public Seniority getSeniority() { return seniority; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public JobStatus getStatus() { return status; }
    public String getIdentityHash() { return identityHash; }
    public String getContentHash() { return contentHash; }
    public String getSalaryInfo() { return salaryInfo; }
    public String getContractInfo() { return contractInfo; }
    public String getBenefits() { return benefits; }
    public Instant getClosedAt() { return closedAt; }
    public String getCareerTrack() { return careerTrack; }
    public String getOpportunityType() { return opportunityType; }
    public Integer getSalaryMin() { return salaryMin; }
    public Integer getSalaryMax() { return salaryMax; }
    public String getContractType() { return contractType; }

    public void setNormalizedTitle(String normalizedTitle) { this.normalizedTitle = normalizedTitle; }
    public void setDescription(String description) { this.description = description; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public void setLocation(String location) { this.location = location; }
    public void setWorkMode(WorkMode workMode) { this.workMode = workMode; }
    public void setSeniority(Seniority seniority) { this.seniority = seniority; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public void setStatus(JobStatus status) { this.status = status; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }
    public void setSalaryInfo(String salaryInfo) { this.salaryInfo = salaryInfo; }
    public void setContractInfo(String contractInfo) { this.contractInfo = contractInfo; }
    public void setBenefits(String benefits) { this.benefits = benefits; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public void setTitle(String title) { this.title = title; }

    public void repointTo(UUID sourceId, String externalId) {
        this.sourceId = sourceId;
        this.externalId = externalId;
    }
    public void setCareerTrack(String careerTrack) { this.careerTrack = careerTrack; }
    public void setOpportunityType(String opportunityType) { this.opportunityType = opportunityType; }
    public void setSalaryMin(Integer salaryMin) { this.salaryMin = salaryMin; }
    public void setSalaryMax(Integer salaryMax) { this.salaryMax = salaryMax; }
    public void setContractType(String contractType) { this.contractType = contractType; }

    public String getAiInsight() { return aiInsight; }
    public Instant getAiAnalyzedAt() { return aiAnalyzedAt; }
    public int getAiFailures() { return aiFailures; }

    public com.jobhunter.ai.domain.JobInsight insight() {
        if (aiInsight == null || contentHash == null || !contentHash.equals(aiContentHash)) {
            return null;
        }
        return com.jobhunter.ai.domain.JobInsight.parse(aiInsight);
    }

    public void applyAiInsight(String json) {
        this.aiInsight = json;
        this.aiContentHash = contentHash;
        this.aiAnalyzedAt = Instant.now();
        this.aiFailures = 0;
    }

    public void markAiFailure() {
        this.aiFailures++;
    }

    public boolean isOpen() {
        return status == JobStatus.OPEN || status == JobStatus.REPUBLISHED;
    }

    public void close(Instant when) {
        if (isOpen()) {
            this.status = JobStatus.CLOSED;
            this.closedAt = when;
        }
    }

    public void reopenIfClosed() {
        if (status == JobStatus.CLOSED) {
            this.status = JobStatus.REPUBLISHED;
            this.closedAt = null;
        }
    }
}

