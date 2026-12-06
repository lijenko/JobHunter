package com.jobhunter.personalization.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Chave composta (usuário, vaga) das tabelas por usuário. */
public class UserJobKey implements Serializable {

    private UUID userId;
    private UUID jobId;

    protected UserJobKey() {
    }

    public UserJobKey(UUID userId, UUID jobId) {
        this.userId = userId;
        this.jobId = jobId;
    }

    public UUID getUserId() { return userId; }
    public UUID getJobId() { return jobId; }

    @Override
    public boolean equals(Object o) {
        return o instanceof UserJobKey k && Objects.equals(userId, k.userId) && Objects.equals(jobId, k.jobId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, jobId);
    }
}
