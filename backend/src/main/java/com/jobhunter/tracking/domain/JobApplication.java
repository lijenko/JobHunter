package com.jobhunter.tracking.domain;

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

/** Candidatura do usuário a uma vaga (coletada ou registrada manualmente). */
@Entity
@Table(name = "applications")
public class JobApplication {

    @Id
    private UUID id;

    /** Vaga coletada (opcional: candidaturas manuais não têm vaga associada). */
    private UUID jobId;

    /** Dono da candidatura (preparação para multiusuário). */
    private UUID userId;

    @Column(nullable = false, length = 150)
    private String companyName;

    @Column(nullable = false, length = 300)
    private String jobTitle;

    @Column(length = 2000)
    private String applyUrl;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private ApplicationStatus status = ApplicationStatus.SAVED;

    private Instant appliedAt;
    private Integer salaryExpectation;
    private Integer negotiatedSalary;

    @Column(length = 150)
    private String recruiterName;

    @Column(length = 300)
    private String recruiterContact;

    @Column(length = 500)
    private String nextStep;

    private Instant nextStepAt;

    @Column(nullable = false)
    private boolean reminderSent = false;

    @Column(length = 10000)
    private String notes;

    @Column(length = 5000)
    private String feedback;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected JobApplication() {
    }

    public JobApplication(UUID jobId, String companyName, String jobTitle, String applyUrl) {
        this.id = UUID.randomUUID();
        this.jobId = jobId;
        this.companyName = companyName;
        this.jobTitle = jobTitle;
        this.applyUrl = applyUrl;
    }

    /** Muda o status; registra a data de envio na primeira vez que a candidatura é enviada. */
    public void moveTo(ApplicationStatus newStatus) {
        if (newStatus.ordinal() >= ApplicationStatus.APPLIED.ordinal() && appliedAt == null
                && newStatus != ApplicationStatus.WITHDRAWN) {
            appliedAt = Instant.now();
        }
        this.status = newStatus;
        touch();
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getCompanyName() { return companyName; }
    public String getJobTitle() { return jobTitle; }
    public String getApplyUrl() { return applyUrl; }
    public ApplicationStatus getStatus() { return status; }
    public Instant getAppliedAt() { return appliedAt; }
    public Integer getSalaryExpectation() { return salaryExpectation; }
    public Integer getNegotiatedSalary() { return negotiatedSalary; }
    public String getRecruiterName() { return recruiterName; }
    public String getRecruiterContact() { return recruiterContact; }
    public String getNextStep() { return nextStep; }
    public Instant getNextStepAt() { return nextStepAt; }
    public boolean isReminderSent() { return reminderSent; }
    public String getNotes() { return notes; }
    public String getFeedback() { return feedback; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setJobId(UUID jobId) { this.jobId = jobId; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }
    public void setAppliedAt(Instant appliedAt) { this.appliedAt = appliedAt; }
    public void setSalaryExpectation(Integer salaryExpectation) { this.salaryExpectation = salaryExpectation; }
    public void setNegotiatedSalary(Integer negotiatedSalary) { this.negotiatedSalary = negotiatedSalary; }
    public void setRecruiterName(String recruiterName) { this.recruiterName = recruiterName; }
    public void setRecruiterContact(String recruiterContact) { this.recruiterContact = recruiterContact; }
    public void setNextStep(String nextStep) { this.nextStep = nextStep; }
    public void setNextStepAt(Instant nextStepAt) {
        if (nextStepAt == null || !nextStepAt.equals(this.nextStepAt)) {
            this.reminderSent = false;
        }
        this.nextStepAt = nextStepAt;
    }
    public void setReminderSent(boolean reminderSent) { this.reminderSent = reminderSent; }
    public void setNotes(String notes) { this.notes = notes; }
    public void setFeedback(String feedback) { this.feedback = feedback; }
}
