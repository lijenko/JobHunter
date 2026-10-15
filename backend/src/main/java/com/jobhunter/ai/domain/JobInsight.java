package com.jobhunter.ai.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.matching.domain.OpportunityType;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Leitura estruturada de uma vaga feita pela IA, já validada. É global (a mesma para todos os usuários) e
 * vale para um conteúdo específico do anúncio. Corrige o que regras fixas não pegam: área real, nível real,
 * engenharia × suporte, bolsa de pesquisa, trainee genérico e vaga afirmativa exclusiva ou preferencial.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record JobInsight(
        boolean techRole,
        String roleArea,
        Seniority seniority,
        Integer minYearsExperience,
        String workType,
        ProgramType programType,
        AffirmativeKind affirmativeKind,
        Set<AffirmativeGroup> affirmativeGroups,
        List<String> requiredSkills,
        List<String> niceToHaveSkills,
        String summary,
        List<String> evidence,
        String model,
        String promptVersion
) {

    public enum ProgramType { NONE, TRAINEE, INTERNSHIP, APPRENTICE, RESEARCH_GRANT }

    public enum AffirmativeKind { NONE, EXCLUSIVE, PREFERENTIAL }

    /** Áreas que a IA pode devolver: as trilhas de tecnologia + suporte de TI e fora de tecnologia. */
    public static final List<String> AREAS = List.of("DEVSECOPS", "APPSEC", "SRE", "PLATFORM", "DEVOPS", "CLOUD",
            "INFRASTRUCTURE", "IT_SUPPORT", "BACKEND", "QA", "DATA", "SOFTWARE", "OTHER_TECH", "NON_TECH");

    private static final ObjectMapper JSON = new ObjectMapper()
            .findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final Map<Seniority, Integer> RANK = Map.of(Seniority.INTERN, 0, Seniority.TRAINEE, 1,
            Seniority.JUNIOR, 2, Seniority.MID, 3, Seniority.SENIOR, 4, Seniority.STAFF, 5, Seniority.PRINCIPAL, 6);

    public JobInsight {
        roleArea = roleArea == null ? "OTHER_TECH" : roleArea;
        seniority = seniority == null ? Seniority.UNKNOWN : seniority;
        workType = workType == null ? "UNKNOWN" : workType;
        programType = programType == null ? ProgramType.NONE : programType;
        affirmativeKind = affirmativeKind == null ? AffirmativeKind.NONE : affirmativeKind;
        affirmativeGroups = affirmativeGroups == null || affirmativeGroups.isEmpty()
                ? EnumSet.noneOf(AffirmativeGroup.class) : EnumSet.copyOf(affirmativeGroups);
        requiredSkills = requiredSkills == null ? List.of() : List.copyOf(requiredSkills);
        niceToHaveSkills = niceToHaveSkills == null ? List.of() : List.copyOf(niceToHaveSkills);
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }

    /** Lê o JSON gravado na vaga; nulo se estiver corrompido (o sistema volta às regras). */
    public static JobInsight parse(String json) {
        try {
            return JSON.readValue(json, JobInsight.class);
        } catch (Exception e) {
            return null;
        }
    }

    public String toJson() {
        try {
            return JSON.writeValueAsString(this);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Trilha segundo a IA (suporte de TI = infraestrutura). */
    @JsonIgnore
    public CareerTrack track() {
        if (!techRole || "NON_TECH".equals(roleArea)) {
            return CareerTrack.NON_TECH;
        }
        if ("IT_SUPPORT".equals(roleArea)) {
            return CareerTrack.INFRASTRUCTURE;
        }
        try {
            return CareerTrack.valueOf(roleArea);
        } catch (IllegalArgumentException e) {
            return CareerTrack.OTHER_TECH;
        }
    }

    /** Engenharia × operacional segundo a IA; nulo se ela não soube dizer. Suporte de TI é operacional. */
    @JsonIgnore
    public OpportunityType opportunityType() {
        if ("IT_SUPPORT".equals(roleArea)) {
            return OpportunityType.OPERATIONAL;
        }
        try {
            return "UNKNOWN".equals(workType) ? null : OpportunityType.valueOf(workType);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Nível efetivo: estágio/aprendiz vira estágio; nível desconhecido pelas regras vem da IA; e a IA pode SUBIR
     * o nível quando as regras viram "júnior/trainee" mas a vaga pede mais (ex.: "Specialist I" com 3+ anos).
     * A IA nunca rebaixa um nível explícito no título.
     */
    public Seniority effectiveSeniority(Seniority byRules) {
        Seniority rule = byRules == null ? Seniority.UNKNOWN : byRules;
        if (programType == ProgramType.INTERNSHIP || programType == ProgramType.APPRENTICE) {
            return Seniority.INTERN;
        }
        if (seniority == Seniority.UNKNOWN) {
            return rule;
        }
        if (rule == Seniority.UNKNOWN) {
            return seniority;
        }
        boolean ruleIsEntry = rule == Seniority.JUNIOR || rule == Seniority.TRAINEE;
        if (ruleIsEntry && RANK.get(seniority) > RANK.get(Seniority.JUNIOR)) {
            return seniority;
        }
        return rule;
    }

    /** Grupos da vaga afirmativa (exclusiva ou preferencial); vazio se aberta a todos. */
    @JsonIgnore
    public Set<AffirmativeGroup> affirmativeTarget() {
        return affirmativeKind == AffirmativeKind.NONE ? EnumSet.noneOf(AffirmativeGroup.class) : affirmativeGroups;
    }
}
