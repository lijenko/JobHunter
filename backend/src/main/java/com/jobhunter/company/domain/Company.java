package com.jobhunter.company.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "companies")
public class Company {

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, unique = true, length = 150)
    private String slug;

    private String websiteUrl;
    private String careersUrl;

    @Column(length = 50)
    private String category;

    @Column(nullable = false)
    private int priority = 3;

    @Column(nullable = false)
    private boolean active = true;

    /** Porte da empresa-alvo: GRANDE ou MEDIO (null = não classificada). */
    @Column(name = "size_tier", length = 20)
    private String sizeTier;

    /** Segmento de atuação (ex.: "Banco", "Fintech", "Consultoria e tecnologia"). */
    @Column(length = 100)
    private String segment;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected Company() {
    }

    public Company(String name, String slug, String category, int priority, String careersUrl) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.slug = slug;
        this.category = category;
        this.priority = priority;
        this.careersUrl = careersUrl;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getWebsiteUrl() { return websiteUrl; }
    public String getCareersUrl() { return careersUrl; }
    public String getCategory() { return category; }
    public int getPriority() { return priority; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public String getSizeTier() { return sizeTier; }
    public String getSegment() { return segment; }

    public void setSizeTier(String sizeTier) { this.sizeTier = sizeTier; }
    public void setSegment(String segment) { this.segment = segment; }

    public void setName(String name) { this.name = name; }
    public void setActive(boolean active) { this.active = active; }
    public void setPriority(int priority) { this.priority = priority; }
    public void setCareersUrl(String careersUrl) { this.careersUrl = careersUrl; }
    public void setWebsiteUrl(String websiteUrl) { this.websiteUrl = websiteUrl; }
}

