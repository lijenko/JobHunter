package com.jobhunter.job.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Versão anterior de uma vaga, gravada quando a própria fonte altera título, descrição ou local. */
@Entity
@Table(name = "job_posting_versions")
public class JobPostingVersion {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID jobId;

    @Column(nullable = false, length = 64)
    private String contentHash;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 20000)
    private String description;

    @Column(length = 300)
    private String location;

    @Column(nullable = false)
    private Instant capturedAt = Instant.now();

    protected JobPostingVersion() {
    }

    public static JobPostingVersion snapshotOf(Job job) {
        JobPostingVersion v = new JobPostingVersion();
        v.id = UUID.randomUUID();
        v.jobId = job.getId();
        v.contentHash = job.getContentHash();
        v.title = job.getTitle();
        v.description = job.getDescription();
        v.location = job.getLocation();
        return v;
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public String getContentHash() { return contentHash; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Instant getCapturedAt() { return capturedAt; }
}
