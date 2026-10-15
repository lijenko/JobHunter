package com.jobhunter.personalization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Estado de uma vaga para um usuário: favorita, descartada, vista, notificada. */
@Entity
@Table(name = "user_job_states")
@IdClass(UserJobKey.class)
public class UserJobState {

    @Id
    private UUID userId;

    @Id
    private UUID jobId;

    @Column(nullable = false)
    private boolean favorite;

    @Column(nullable = false)
    private boolean discarded;

    private Instant seenAt;
    private Instant notifiedAt;
    private Instant applyClickedAt;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected UserJobState() {
    }

    public UserJobState(UUID userId, UUID jobId) {
        this.userId = userId;
        this.jobId = jobId;
    }

    public UUID getUserId() { return userId; }
    public UUID getJobId() { return jobId; }
    public boolean isFavorite() { return favorite; }
    public boolean isDiscarded() { return discarded; }
    public Instant getSeenAt() { return seenAt; }
    public Instant getNotifiedAt() { return notifiedAt; }
    public Instant getApplyClickedAt() { return applyClickedAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markApplyClicked() { applyClickedAt = Instant.now(); markSeen(); touch(); }

    public void setFavorite(boolean favorite) { this.favorite = favorite; touch(); }
    public void setDiscarded(boolean discarded) { this.discarded = discarded; touch(); }
    public void markSeen() { if (seenAt == null) { seenAt = Instant.now(); touch(); } }
    public void markNotified() { this.notifiedAt = Instant.now(); touch(); }
    public void setNotifiedAt(Instant notifiedAt) { this.notifiedAt = notifiedAt; touch(); }

    public boolean isNotified() { return notifiedAt != null; }

    private void touch() { this.updatedAt = Instant.now(); }
}
