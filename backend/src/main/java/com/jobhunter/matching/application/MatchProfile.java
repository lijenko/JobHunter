package com.jobhunter.matching.application;

import java.util.List;

/**
 * Perfil efetivo usado no cálculo do score: skills (com peso pela proficiência),
 * cargos desejados, localizações e preferências. Montado a partir do perfil salvo
 * no banco ou, na ausência dele, do application.yml.
 */
public record MatchProfile(
        int version,
        List<ProfileSkill> skills,
        List<String> desiredRoles,
        List<String> desiredLocations,
        List<String> negativeKeywords,
        List<String> nonTechKeywords,
        Integer minSalary,
        boolean acceptInternational,
        String languages
) {

    /** Skill do candidato. {@code weight}: 1.0 experiência comprovada, 0.6 familiaridade, 0.3 em estudo. */
    public record ProfileSkill(String name, double weight, String proficiency) {
    }

    public MatchProfile {
        skills = skills == null ? List.of() : List.copyOf(skills);
        desiredRoles = desiredRoles == null ? List.of() : List.copyOf(desiredRoles);
        desiredLocations = desiredLocations == null ? List.of() : List.copyOf(desiredLocations);
        negativeKeywords = negativeKeywords == null ? List.of() : List.copyOf(negativeKeywords);
        nonTechKeywords = nonTechKeywords == null ? List.of() : List.copyOf(nonTechKeywords);
    }

    public static MatchProfile fromProperties(MatchProfileProperties p) {
        return new MatchProfile(0,
                p.desiredTechnologies().stream().map(t -> new ProfileSkill(t, 1.0, "EXPERIENCED")).toList(),
                p.desiredRoles(), p.desiredLocations(), p.negativeKeywords(), p.nonTechKeywords(),
                null, false, null);
    }
}
