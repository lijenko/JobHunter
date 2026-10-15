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

    private Integer matchScore;

    /** Texto de salário extraído da descrição, ex.: "R$ 3.500,00" ou "R$ 3.000 a R$ 4.500". */
    @Column(length = 200)
    private String salaryInfo;

    /** Duração de contrato extraída, ex.: "contrato de 24 meses". */
    @Column(length = 200)
    private String contractInfo;

    /** Benefícios detectados, ex.: "Vale Refeição, Plano de Saúde, Gympass". */
    @Column(length = 500)
    private String benefits;

    @Column(nullable = false)
    private boolean favorite = false;

    @Column(nullable = false)
    private boolean notified = false;

    /** Vaga da busca prioritária (empresa-alvo + cargo de entrada) → alerta de URGÊNCIA. */
    @Column(columnDefinition = "boolean default false")
    private Boolean urgent = false;

    /** Score abaixo do mínimo: fica oculta, mas é reavaliada quando o perfil ou as regras mudam. */
    @Column(nullable = false)
    private boolean archived = false;

    /** Descartada manualmente pelo usuário. */
    @Column(nullable = false)
    private boolean discarded = false;

    /** Por que a vaga está oculta (score baixo ou regras das configurações). Nulo = visível. */
    @Column(length = 1000)
    private String hiddenReason;

    /** Alinhamento à trilha DevSecOps (0-100), calculado pelo matching. */
    private Integer devsecopsScore;

    @Column(length = 40)
    private String careerTrack;

    @Column(length = 20)
    private String opportunityType;

    /** Salário mensal divulgado (BRL), extraído de salaryInfo. */
    private Integer salaryMin;
    private Integer salaryMax;

    @Column(length = 20)
    private String contractType;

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
    public Integer getMatchScore() { return matchScore; }
    public String getSalaryInfo() { return salaryInfo; }
    public String getContractInfo() { return contractInfo; }
    public String getBenefits() { return benefits; }
    public boolean isFavorite() { return favorite; }
    public boolean isNotified() { return notified; }
    public boolean isUrgent() { return Boolean.TRUE.equals(urgent); }
    public Instant getClosedAt() { return closedAt; }
    public boolean isArchived() { return archived; }
    public boolean isDiscarded() { return discarded; }
    public String getHiddenReason() { return hiddenReason; }
    public void setHiddenReason(String hiddenReason) {
        this.hiddenReason = hiddenReason != null && hiddenReason.length() > 1000 ? hiddenReason.substring(0, 1000) : hiddenReason;
    }
    public Integer getDevsecopsScore() { return devsecopsScore; }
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
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }
    public void setSalaryInfo(String salaryInfo) { this.salaryInfo = salaryInfo; }
    public void setContractInfo(String contractInfo) { this.contractInfo = contractInfo; }
    public void setBenefits(String benefits) { this.benefits = benefits; }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }
    public void setNotified(boolean notified) { this.notified = notified; }
    public void setUrgent(boolean urgent) { this.urgent = urgent; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public void setTitle(String title) { this.title = title; }
    public void setArchived(boolean archived) { this.archived = archived; }
    public void setDiscarded(boolean discarded) { this.discarded = discarded; }
    public void setDevsecopsScore(Integer devsecopsScore) { this.devsecopsScore = devsecopsScore; }
    public void setCareerTrack(String careerTrack) { this.careerTrack = careerTrack; }
    public void setOpportunityType(String opportunityType) { this.opportunityType = opportunityType; }
    public void setSalaryMin(Integer salaryMin) { this.salaryMin = salaryMin; }
    public void setSalaryMax(Integer salaryMax) { this.salaryMax = salaryMax; }
    public void setContractType(String contractType) { this.contractType = contractType; }

    public boolean isOpen() {
        return status == JobStatus.OPEN || status == JobStatus.REPUBLISHED;
    }

    /** Marca como encerrada (não encontrada na fonte). */
    public void close(Instant when) {
        if (isOpen()) {
            this.status = JobStatus.CLOSED;
            this.closedAt = when;
        }
    }

    /** Vaga encerrada que voltou a aparecer na fonte. */
    public void reopenIfClosed() {
        if (status == JobStatus.CLOSED) {
            this.status = JobStatus.REPUBLISHED;
            this.closedAt = null;
        }
    }
}

