package com.jobhunter.salary.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Salário divulgado por uma vaga (amostra para estimar vagas comparáveis que não divulgam). */
@Entity
@Table(name = "salary_observations")
public class SalaryObservation {

    @Id
    private UUID jobId;

    @Column(length = 150)
    private String companyName;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 40)
    private String careerTrack;

    @Column(length = 30)
    private String seniority;

    @Column(length = 20)
    private String contractType;

    @Column(length = 300)
    private String location;

    @Column(nullable = false)
    private int amountMin;

    @Column(nullable = false)
    private int amountMax;

    @Column(length = 2000)
    private String url;

    @Column(nullable = false)
    private Instant observedAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected SalaryObservation() {
    }

    public SalaryObservation(UUID jobId, Instant observedAt) {
        this.jobId = jobId;
        this.observedAt = observedAt;
    }

    public void update(String companyName, String title, String careerTrack, String seniority, String contractType,
                       String location, int amountMin, int amountMax, String url) {
        this.companyName = cut(companyName, 150);
        this.title = cut(title, 300);
        this.careerTrack = careerTrack;
        this.seniority = seniority;
        this.contractType = contractType;
        this.location = cut(location, 300);
        this.amountMin = amountMin;
        this.amountMax = amountMax;
        this.url = cut(url, 2000);
        this.updatedAt = Instant.now();
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /** Valor representativo da amostra (meio da faixa). */
    public int midpoint() {
        return (amountMin + amountMax) / 2;
    }

    public UUID getJobId() { return jobId; }
    public String getCompanyName() { return companyName; }
    public String getTitle() { return title; }
    public String getCareerTrack() { return careerTrack; }
    public String getSeniority() { return seniority; }
    public String getContractType() { return contractType; }
    public String getLocation() { return location; }
    public int getAmountMin() { return amountMin; }
    public int getAmountMax() { return amountMax; }
    public String getUrl() { return url; }
    public Instant getObservedAt() { return observedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
