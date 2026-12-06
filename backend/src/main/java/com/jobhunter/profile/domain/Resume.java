package com.jobhunter.profile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Currículo importado. Guarda apenas o texto extraído (o arquivo original não é armazenado). */
@Entity
@Table(name = "resumes")
public class Resume {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID profileId;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(length = 100)
    private String contentType;

    @Column(nullable = false)
    private long sizeBytes;

    @Column(length = 200000)
    private String extractedText;

    @Column(length = 64)
    private String textHash;

    @Column(nullable = false)
    private Instant uploadedAt = Instant.now();

    protected Resume() {
    }

    public Resume(UUID profileId, String fileName, String contentType, long sizeBytes, String extractedText,
                  String textHash) {
        this.id = UUID.randomUUID();
        this.profileId = profileId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.extractedText = extractedText;
        this.textHash = textHash;
    }

    public UUID getId() { return id; }
    public UUID getProfileId() { return profileId; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getExtractedText() { return extractedText; }
    public String getTextHash() { return textHash; }
    public Instant getUploadedAt() { return uploadedAt; }
}
