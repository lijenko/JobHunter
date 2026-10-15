package com.jobhunter.notification.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID jobId;

    @Column(nullable = false, length = 10000)
    private String message;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(nullable = false)
    private int attempts = 0;

    private Instant nextAttemptAt;
    private Instant deliveredAt;

    @Column(length = 2000)
    private String lastError;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected Notification() {
    }

    public Notification(UUID jobId, String message) {
        this.id = UUID.randomUUID();
        this.jobId = jobId;
        this.message = message;
        this.nextAttemptAt = Instant.now();
    }

    /** Retry com backoff: 30s, 2min, 10min, 1h */
    private static final long[] BACKOFF_SECONDS = {30, 120, 600, 3600};

    public void markDelivered() {
        this.status = NotificationStatus.DELIVERED;
        this.deliveredAt = Instant.now();
    }

    public void markFailed(String error) {
        this.attempts++;
        this.lastError = error != null && error.length() > 2000 ? error.substring(0, 2000) : error;
        if (this.attempts >= 5) {
            this.status = NotificationStatus.FAILED;
        } else {
            this.status = NotificationStatus.RETRYING;
            this.nextAttemptAt = Instant.now().plusSeconds(BACKOFF_SECONDS[Math.min(attempts - 1, BACKOFF_SECONDS.length - 1)]);
        }
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public String getMessage() { return message; }
    public NotificationStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
}

