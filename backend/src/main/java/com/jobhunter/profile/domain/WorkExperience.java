package com.jobhunter.profile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "work_experiences")
public class WorkExperience {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID profileId;

    @Column(nullable = false, length = 150)
    private String company;

    @Column(nullable = false, length = 150)
    private String title;

    private LocalDate startDate;
    private LocalDate endDate;

    @Column(nullable = false)
    private boolean currentJob = false;

    @Column(length = 5000)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DataOrigin source;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected WorkExperience() {
    }

    public WorkExperience(UUID profileId, String company, String title, DataOrigin source) {
        this.id = UUID.randomUUID();
        this.profileId = profileId;
        this.company = company;
        this.title = title;
        this.source = source;
    }

    public UUID getId() { return id; }
    public UUID getProfileId() { return profileId; }
    public String getCompany() { return company; }
    public String getTitle() { return title; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public boolean isCurrentJob() { return currentJob; }
    public String getDescription() { return description; }
    public DataOrigin getSource() { return source; }
    public Instant getCreatedAt() { return createdAt; }

    public void setCompany(String company) { this.company = company; }
    public void setTitle(String title) { this.title = title; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public void setCurrentJob(boolean currentJob) { this.currentJob = currentJob; }
    public void setDescription(String description) { this.description = description; }
}
