package com.jobhunter.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Uma chamada de IA: o que foi pedido (tipo, versão do prompt, modelo, hash da entrada), o resultado validado
 * ou o erro, e o custo em tokens. Serve de cache (mesma entrada = mesma resposta, sem pagar de novo) e de
 * telemetria de custo.
 */
@Entity
@Table(name = "ai_analyses")
public class AiAnalysis {

    public static final String JOB_EXTRACTION = "JOB_EXTRACTION";
    public static final String RESUME_EXTRACTION = "RESUME_EXTRACTION";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    @Id
    private UUID id;

    private UUID jobId;

    private UUID userId;

    @Column(nullable = false, length = 40)
    private String analysisType;

    @Column(nullable = false, length = 60)
    private String promptId;

    @Column(nullable = false, length = 20)
    private String promptVersion;

    @Column(nullable = false, length = 100)
    private String model;

    private Integer profileVersion;

    @Column(nullable = false, length = 64)
    private String inputHash;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(length = 60000)
    private String output;

    @Column(length = 2000)
    private String error;

    private Integer inputTokens;
    private Integer outputTokens;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected AiAnalysis() {
    }

    public AiAnalysis(String analysisType, String promptVersion, String model, String inputHash, UUID jobId, UUID userId) {
        this.id = UUID.randomUUID();
        this.analysisType = analysisType;
        this.promptId = analysisType.toLowerCase();
        this.promptVersion = promptVersion;
        this.model = model;
        this.inputHash = inputHash;
        this.jobId = jobId;
        this.userId = userId;
    }

    public AiAnalysis succeeded(String output, String model, Integer inputTokens, Integer outputTokens) {
        this.status = SUCCESS;
        this.output = output;
        if (model != null && !model.isBlank()) {
            this.model = model.length() > 100 ? model.substring(0, 100) : model;
        }
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        return this;
    }

    public AiAnalysis failed(String error, Integer inputTokens, Integer outputTokens) {
        this.status = FAILED;
        this.error = error != null && error.length() > 2000 ? error.substring(0, 2000) : error;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        return this;
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public UUID getUserId() { return userId; }
    public String getAnalysisType() { return analysisType; }
    public String getPromptVersion() { return promptVersion; }
    public String getModel() { return model; }
    public String getInputHash() { return inputHash; }
    public String getStatus() { return status; }
    public String getOutput() { return output; }
    public String getError() { return error; }
    public Integer getInputTokens() { return inputTokens; }
    public Integer getOutputTokens() { return outputTokens; }
    public Instant getCreatedAt() { return createdAt; }
}
