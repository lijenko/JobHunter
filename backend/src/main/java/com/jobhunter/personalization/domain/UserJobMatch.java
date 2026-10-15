package com.jobhunter.personalization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Avaliação de uma vaga para um usuário: score com o perfil dele, visibilidade pelas regras dele
 * (com o motivo quando oculta) e urgência. Só existe para vagas que passaram no pré-filtro do usuário
 * ou que ele marcou (favorita, descarte, candidatura).
 */
@Entity
@Table(name = "user_job_matches")
@IdClass(UserJobKey.class)
public class UserJobMatch {

    @Id
    private UUID userId;

    @Id
    private UUID jobId;

    @Column(nullable = false)
    private int score;

    private Integer devsecopsScore;

    @Column(nullable = false)
    private boolean visible;

    @Column(length = 1000)
    private String hiddenReason;

    @Column(nullable = false)
    private boolean urgent;

    @Column(nullable = false)
    private int profileVersion;

    @Column(nullable = false)
    private int settingsVersion;

    @Column(nullable = false, length = 20)
    private String scoringVersion;

    @Column(nullable = false)
    private Instant calculatedAt = Instant.now();

    protected UserJobMatch() {
    }

    public UserJobMatch(UUID userId, UUID jobId) {
        this.userId = userId;
        this.jobId = jobId;
    }

    /** @return true se algo visível ao usuário mudou (para evitar gravações desnecessárias) */
    public boolean update(int score, Integer devsecopsScore, boolean visible, String hiddenReason, boolean urgent,
                          int profileVersion, int settingsVersion, String scoringVersion) {
        String reason = hiddenReason != null && hiddenReason.length() > 1000 ? hiddenReason.substring(0, 1000) : hiddenReason;
        boolean changed = this.score != score || !java.util.Objects.equals(this.devsecopsScore, devsecopsScore)
                || this.visible != visible || !java.util.Objects.equals(this.hiddenReason, reason)
                || this.urgent != urgent || this.profileVersion != profileVersion
                || this.settingsVersion != settingsVersion || !scoringVersion.equals(this.scoringVersion);
        this.score = score;
        this.devsecopsScore = devsecopsScore;
        this.visible = visible;
        this.hiddenReason = reason;
        this.urgent = urgent;
        this.profileVersion = profileVersion;
        this.settingsVersion = settingsVersion;
        this.scoringVersion = scoringVersion;
        if (changed) {
            this.calculatedAt = Instant.now();
        }
        return changed;
    }

    public UUID getUserId() { return userId; }
    public UUID getJobId() { return jobId; }
    public int getScore() { return score; }
    public Integer getDevsecopsScore() { return devsecopsScore; }
    public boolean isVisible() { return visible; }
    public String getHiddenReason() { return hiddenReason; }
    public boolean isUrgent() { return urgent; }
    public int getProfileVersion() { return profileVersion; }
    public int getSettingsVersion() { return settingsVersion; }
    public String getScoringVersion() { return scoringVersion; }
    public Instant getCalculatedAt() { return calculatedAt; }
}
