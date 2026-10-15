package com.jobhunter.profile.domain;

/** Nível de domínio declarado pelo candidato; define o peso da skill no matching. */
public enum SkillProficiency {
    /** Experiência comprovada (projetos/trabalho). */
    EXPERIENCED(1.0),
    /** Já usou, mas sem experiência sólida. */
    FAMILIAR(0.6),
    /** Em estudo — não conta como experiência comprovada. */
    LEARNING(0.3);

    private final double weight;

    SkillProficiency(double weight) {
        this.weight = weight;
    }

    public double weight() {
        return weight;
    }
}
