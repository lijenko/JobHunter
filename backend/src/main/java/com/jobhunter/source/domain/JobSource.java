package com.jobhunter.source.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "job_sources")
public class JobSource {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID companyId;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 50)
    private SourceType sourceType;

    @Column(nullable = false, length = 2000)
    private String endpointUrl;

    /** Configuração extra, ex.: board token, filtros de keyword etc. */
    @Column(length = 2000)
    private String configuration;

    @Column(nullable = false)
    private int pollingIntervalSeconds = 900;

    private Instant nextRunAt;
    private Instant lastSuccessAt;
    private Instant lastFailureAt;

    @Column(nullable = false)
    private int consecutiveFailures = 0;

    @Column(nullable = false)
    private boolean active = true;

    /** Fonte da busca prioritária: coletada antes de todas as outras no startup. */
    @Column(columnDefinition = "boolean default false")
    private Boolean priority = false;

    /** Circuit breaker simples: quando aberto, a fonte fica pausada até este horário. */
    private Instant circuitOpenUntil;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected JobSource() {
    }

    public JobSource(UUID companyId, String name, SourceType sourceType, String endpointUrl, int pollingIntervalSeconds) {
        this.id = UUID.randomUUID();
        this.companyId = companyId;
        this.name = name;
        this.sourceType = sourceType;
        this.endpointUrl = endpointUrl;
        this.pollingIntervalSeconds = pollingIntervalSeconds;
        this.nextRunAt = Instant.now();
    }

    public void markSuccess(Instant now, long jitterSeconds) {
        this.lastSuccessAt = now;
        this.consecutiveFailures = 0;
        this.circuitOpenUntil = null;
        this.nextRunAt = now.plusSeconds(pollingIntervalSeconds + jitterSeconds);
    }

    public void markFailure(Instant now, long jitterSeconds) {
        this.lastFailureAt = now;
        this.consecutiveFailures++;
        if (this.consecutiveFailures >= 5) {
            // Circuit breaker: abre por 30 minutos após 5 falhas consecutivas
            this.circuitOpenUntil = now.plusSeconds(1800);
        }
        this.nextRunAt = now.plusSeconds(pollingIntervalSeconds + jitterSeconds);
    }

    public boolean isCircuitOpen(Instant now) {
        return circuitOpenUntil != null && circuitOpenUntil.isAfter(now);
    }

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public String getName() { return name; }
    public SourceType getSourceType() { return sourceType; }
    public String getEndpointUrl() { return endpointUrl; }
    public String getConfiguration() { return configuration; }
    public int getPollingIntervalSeconds() { return pollingIntervalSeconds; }
    public Instant getNextRunAt() { return nextRunAt; }
    public Instant getLastSuccessAt() { return lastSuccessAt; }
    public Instant getLastFailureAt() { return lastFailureAt; }
    public int getConsecutiveFailures() { return consecutiveFailures; }
    public boolean isActive() { return active; }
    public boolean isPriority() { return Boolean.TRUE.equals(priority); }

    public void setPriority(boolean priority) { this.priority = priority; }
    public void setActive(boolean active) { this.active = active; }
    public void setConfiguration(String configuration) { this.configuration = configuration; }
    public void setNextRunAt(Instant nextRunAt) { this.nextRunAt = nextRunAt; }
    public void setPollingIntervalSeconds(int seconds) { this.pollingIntervalSeconds = seconds; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }
}

