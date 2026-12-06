package com.jobhunter.profile.domain;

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

@Entity
@Table(name = "skills")
public class Skill {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID profileId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private SkillProficiency proficiency;

    private Integer yearsExperience;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DataOrigin source;

    /** Onde a skill foi comprovada (ex.: trecho do currículo ou projeto). */
    @Column(length = 500)
    private String evidence;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected Skill() {
    }

    public Skill(UUID profileId, String name, SkillProficiency proficiency, DataOrigin source) {
        this.id = UUID.randomUUID();
        this.profileId = profileId;
        this.name = name.trim();
        this.proficiency = proficiency;
        this.source = source;
    }

    public UUID getId() { return id; }
    public UUID getProfileId() { return profileId; }
    public String getName() { return name; }
    public SkillProficiency getProficiency() { return proficiency; }
    public Integer getYearsExperience() { return yearsExperience; }
    public DataOrigin getSource() { return source; }
    public String getEvidence() { return evidence; }
    public Instant getCreatedAt() { return createdAt; }

    public void setName(String name) { this.name = name.trim(); }
    public void setProficiency(SkillProficiency proficiency) { this.proficiency = proficiency; }
    public void setYearsExperience(Integer yearsExperience) { this.yearsExperience = yearsExperience; }
    public void setEvidence(String evidence) {
        this.evidence = evidence != null && evidence.length() > 500 ? evidence.substring(0, 500) : evidence;
    }
}
