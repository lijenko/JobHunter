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

/** Linha do tempo da candidatura: criação, mudanças de etapa, notas, feedback. */
@Entity
@Table(name = "application_events")
public class ApplicationEvent {

    public enum Type { CREATED, STATUS_CHANGED, NOTE, FEEDBACK, REMINDER }

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private Type type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private ApplicationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private ApplicationStatus toStatus;

    @Column(length = 5000)
    private String description;

    @Column(nullable = false)
    private Instant occurredAt = Instant.now();

    protected ApplicationEvent() {
    }

    public ApplicationEvent(UUID applicationId, Type type, ApplicationStatus fromStatus, ApplicationStatus toStatus,
                            String description) {
        this.id = UUID.randomUUID();
        this.applicationId = applicationId;
        this.type = type;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.description = description != null && description.length() > 5000 ? description.substring(0, 5000)
                : description;
    }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public Type getType() { return type; }
    public ApplicationStatus getFromStatus() { return fromStatus; }
    public ApplicationStatus getToStatus() { return toStatus; }
    public String getDescription() { return description; }
    public Instant getOccurredAt() { return occurredAt; }
}
