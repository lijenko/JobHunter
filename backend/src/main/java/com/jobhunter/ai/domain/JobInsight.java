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

    @JsonIgnore
    public Set<AffirmativeGroup> affirmativeTarget() {
        return affirmativeKind == AffirmativeKind.NONE ? EnumSet.noneOf(AffirmativeGroup.class) : affirmativeGroups;
    }
}
