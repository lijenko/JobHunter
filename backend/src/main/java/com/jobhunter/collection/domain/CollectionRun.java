package com.jobhunter.collection.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "collection_runs")
public class CollectionRun {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID sourceId;

    @Column(nullable = false)
    private Instant startedAt;

    private Instant finishedAt;

    @Column(nullable = false)
    private boolean success;

    private int jobsFound;
    private int newJobs;
    private int updatedJobs;

    @Column(length = 100)
    private String errorCode;

    @Column(length = 2000)
    private String errorMessage;

    protected CollectionRun() {
    }

    public CollectionRun(UUID sourceId) {
        this.id = UUID.randomUUID();
        this.sourceId = sourceId;
        this.startedAt = Instant.now();
    }

    public void finishSuccess(int jobsFound, int newJobs, int updatedJobs) {
        this.finishedAt = Instant.now();
        this.success = true;
        this.jobsFound = jobsFound;
        this.newJobs = newJobs;
        this.updatedJobs = updatedJobs;
    }

    public void finishFailure(String errorCode, String errorMessage) {
        this.finishedAt = Instant.now();
        this.success = false;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage != null && errorMessage.length() > 2000
                ? errorMessage.substring(0, 2000) : errorMessage;
    }

    public UUID getId() { return id; }
    public UUID getSourceId() { return sourceId; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public boolean isSuccess() { return success; }
    public int getJobsFound() { return jobsFound; }
    public int getNewJobs() { return newJobs; }
    public int getUpdatedJobs() { return updatedJobs; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}

