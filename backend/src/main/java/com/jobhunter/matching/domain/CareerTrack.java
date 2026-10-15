package com.jobhunter.matching.domain;

/**
 * Trilha profissional da vaga e seu alinhamento (0-1) ao objetivo de carreira DevSecOps.
 */
public enum CareerTrack {
    DEVSECOPS("DevSecOps", 1.0),
    APPSEC("Application/Cloud Security", 0.95),
    SRE("SRE", 0.9),
    PLATFORM("Platform Engineering", 0.9),
    DEVOPS("DevOps", 0.9),
    CLOUD("Cloud", 0.85),
    INFRASTRUCTURE("Infraestrutura", 0.7),
    BACKEND("Backend", 0.7),
    QA("QA / Testes", 0.45),
    DATA("Dados / IA", 0.4),
    SOFTWARE("Software Engineering", 0.65),
    TECH_PROGRAM("Programa de entrada em tecnologia", 0.6),
    OTHER_TECH("Outra área de tecnologia", 0.35),
    NON_TECH("Fora de tecnologia", 0.0),
    UNKNOWN("Não identificada", 0.4);

    private final String label;
    private final double alignment;

    CareerTrack(String label, double alignment) {
        this.label = label;
        this.alignment = alignment;
    }

    public String label() {
        return label;
    }

    public double alignment() {
        return alignment;
    }

    public boolean isTech() {
        return this != NON_TECH && this != UNKNOWN;
    }
}
