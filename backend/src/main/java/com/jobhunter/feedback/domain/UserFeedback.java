package com.jobhunter.feedback.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Rótulo do usuário para uma vaga (relevante ou não, com o motivo). Forma o conjunto usado para medir
 * a qualidade do ranking. Guarda um retrato da vaga e do score no momento do rótulo.
 */
@Entity
@Table(name = "user_feedback")
public class UserFeedback {

    public enum Label { RELEVANT, IRRELEVANT }

    /** Motivos de rejeição (e, opcionalmente, de aprovação). */
    public enum Reason {
        SENIORITY("Nível"),
        OPERATIONAL("Operacional / suporte"),
        CAREER("Área ou trajetória"),
        TECH_STACK("Tecnologias"),
        COMPANY("Empresa"),
        WORK_MODE("Modalidade"),
        LOCATION("Local"),
        SALARY("Salário"),
        AFFIRMATIVE("Vaga afirmativa"),
        DUPLICATE("Vaga repetida"),
        CLOSED("Vaga encerrada / link morto"),
        GOOD_MATCH("Combina com meu perfil"),
        OTHER("Outro");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID jobId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Label label;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private Reason reason;

    @Column(length = 1000)
    private String freeText;

    @Column(nullable = false, length = 300)
    private String jobTitle;

    @Column(length = 150)
    private String companyName;

    private Integer scoreAtLabel;
    private Integer devsecopsAtLabel;

    @Column(nullable = false)
    private boolean visibleAtLabel;

    @Column(length = 20)
    private String scoringVersion;

    private Integer profileVersion;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected UserFeedback() {
    }

    public UserFeedback(UUID userId, UUID jobId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.jobId = jobId;
    }

    /** Atualiza o rótulo e o retrato da vaga (o último rótulo vale). */
    public void label(Label label, Reason reason, String freeText, String jobTitle, String companyName,
                      Integer score, Integer devsecops, boolean visible, String scoringVersion, Integer profileVersion) {
        this.label = label;
        this.reason = reason;
        this.freeText = freeText == null || freeText.isBlank() ? null
                : freeText.length() > 1000 ? freeText.substring(0, 1000) : freeText.trim();
        this.jobTitle = jobTitle.length() > 300 ? jobTitle.substring(0, 300) : jobTitle;
        this.companyName = companyName != null && companyName.length() > 150 ? companyName.substring(0, 150) : companyName;
        this.scoreAtLabel = score;
        this.devsecopsAtLabel = devsecops;
        this.visibleAtLabel = visible;
        this.scoringVersion = scoringVersion;
        this.profileVersion = profileVersion;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getJobId() { return jobId; }
    public Label getLabel() { return label; }
    public Reason getReason() { return reason; }
    public String getFreeText() { return freeText; }
    public String getJobTitle() { return jobTitle; }
    public String getCompanyName() { return companyName; }
    public Integer getScoreAtLabel() { return scoreAtLabel; }
    public Integer getDevsecopsAtLabel() { return devsecopsAtLabel; }
    public boolean isVisibleAtLabel() { return visibleAtLabel; }
    public String getScoringVersion() { return scoringVersion; }
    public Integer getProfileVersion() { return profileVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
