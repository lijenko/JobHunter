package com.jobhunter.profile.domain;

public enum SkillProficiency {
    EXPERIENCED(1.0),
    FAMILIAR(0.6),
    LEARNING(0.3);

    private final double weight;

    SkillProficiency(double weight) {
        this.weight = weight;
    }

    public double weight() {
        return weight;
    }
}
