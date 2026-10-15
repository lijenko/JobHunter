package com.jobhunter.matching.domain;

/** Grupos de vagas afirmativas/exclusivas. O usuário marca de quais faz parte. */
public enum AffirmativeGroup {
    BLACK_BROWN("Pessoas negras (pretas e pardas)"),
    WOMEN("Mulheres"),
    PCD("Pessoas com deficiência (PCD)"),
    LGBTQIA("Pessoas LGBTQIA+"),
    TRANS("Pessoas trans"),
    INDIGENOUS("Pessoas indígenas"),
    FIFTY_PLUS("Pessoas 50+"),
    REFUGEES("Pessoas refugiadas"),
    NEURODIVERGENT("Pessoas neurodivergentes");

    private final String label;

    AffirmativeGroup(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
