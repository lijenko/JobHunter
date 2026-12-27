package com.jobhunter.notification.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    private UUID id;

    @Column
    private UUID jobId;

    @Column(nullable = false, length = 10000)
    private String message;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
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

    private UUID userId;

    @Column(length = 20)
    private String channel;

    @Column(length = 20)
    private String kind;

    @Column(length = 200, unique = true)
    private String dedupeKey;

    protected Notification() {
    }

    public Notification(UUID userId, UUID jobId, String channel, String kind, String message) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.jobId = jobId;
        this.channel = channel;
        this.kind = kind;
        this.message = message;
        this.dedupeKey = dedupeKey(userId, channel, jobId);
        this.nextAttemptAt = Instant.now();
    }

    public static String dedupeKey(UUID userId, String channel, UUID jobId) {
        return userId + ":" + channel + ":" + jobId;
    }

    public static Notification digest(UUID userId, String channel, LocalDate day, String message) {
        Notification n = new Notification();
        n.id = UUID.randomUUID();
        n.userId = userId;
        n.channel = channel;
        n.kind = "DIGEST";
        n.message = message;
        n.dedupeKey = digestKey(userId, channel, day);
        n.nextAttemptAt = Instant.now();
        return n;
    }

    public static String digestKey(UUID userId, String channel, LocalDate day) {
        return userId + ":" + channel + ":digest:" + day;
    }

    public UUID getUserId() { return userId; }
    public String getChannel() { return channel; }
    public String getKind() { return kind; }
    public String getDedupeKey() { return dedupeKey; }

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

