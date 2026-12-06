package com.jobhunter.tracking.domain;

/** Etapas do funil de candidatura (colunas do Kanban). */
public enum ApplicationStatus {
    SAVED("Vaga salva"),
    PLANNING("Planejando candidatura"),
    APPLIED("Candidatura enviada"),
    IN_REVIEW("Em análise"),
    RECRUITER_CONTACT("Contato com recrutador"),
    HR_INTERVIEW("Entrevista RH"),
    TECH_INTERVIEW("Entrevista técnica"),
    TECH_TEST("Teste técnico"),
    FINAL_INTERVIEW("Entrevista final"),
    OFFER("Proposta recebida"),
    HIRED("Aprovado"),
    REJECTED("Reprovado"),
    WITHDRAWN("Desistência");

    private final String label;

    ApplicationStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isInterview() {
        return this == HR_INTERVIEW || this == TECH_INTERVIEW || this == TECH_TEST || this == FINAL_INTERVIEW;
    }

    public boolean isActive() {
        return this != HIRED && this != REJECTED && this != WITHDRAWN && this != SAVED;
    }
}
