package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class PrioritySearchMatcher {
    private static final Pattern TECH_TITLE = Pattern.compile(
            "\\b(tecnologia|technology|tech|ti|it|software|sistemas|systems|desenvolv\\w*|developer|dev"
                    + "|programador\\w*|programming|dados|data|cloud|devops|sre|qa|sdet|sde|java|python"
                    + "|back.?end|front.?end|full.?stack|mobile|android|ios|machine learning|ml|ai"
                    + "|intelig\\w* artificial|cientista|scientist|infraestrutura|infrastructure|ciberseguranca"
                    + "|cybersecurity|seguranca da informacao|ciencia da computacao|computer science"
                    + "|engenharia de (software|dados|computacao|sistemas)"
                    + "|engenheir\\w*(\\(a\\))? de (software|dados|computacao|sistemas|machine learning))\\b");

    private static final Pattern GENERIC_PROGRAM_TITLE = Pattern.compile(
            "\\b(trainee|graduate|early[\\s-]?careers?|new[\\s-]?grad\\w*|programa)\\b");

    private static final Pattern TECH_DESCRIPTION = Pattern.compile(
            "\\b(tecnologia|technology|software|sistemas|programacao|programming|dados|cloud|devops"
                    + "|engenharia de (software|dados)|machine learning|ciencia de dados|data science"
                    + "|ciencia da computacao|computer science|ti)\\b");

    private final boolean enabled;
    private final int minScore;
    private final List<Pattern> companyPatterns;
    private final List<Pattern> titlePatterns;
    private final List<Pattern> excludePatterns;
    private final List<Pattern> technologyPatterns;

    public PrioritySearchMatcher(PrioritySearchProperties properties, MatchProfileProperties profile) {
        this.enabled = properties.enabled();
        this.minScore = properties.minScore();
        this.companyPatterns = properties.companies().stream()
                .map(PrioritySearchMatcher::normalize)
                .filter(name -> !name.isBlank())
                .map(name -> Pattern.compile("\\b" + Pattern.quote(name) + "\\b"))
                .toList();
        this.titlePatterns = properties.titlePatterns().stream().map(Pattern::compile).toList();
        this.excludePatterns = properties.excludePatterns().stream().map(Pattern::compile).toList();
        this.technologyPatterns = profile.desiredTechnologies().stream()
                .map(PrioritySearchMatcher::normalize)
                .filter(tech -> !tech.isBlank())
                .map(tech -> Pattern.compile("(?<![\\w.])" + Pattern.quote(tech) + "(?![\\w])"))
                .toList();
    }

    public boolean matches(Job job, Company company, Integer score) {
        return matches(job.getTitle(), job.getDescription(), company != null ? company.getName() : null, score);
    }

    public boolean matches(String title, String description, String companyName, Integer score) {
        if (!enabled || title == null || companyName == null || score == null || score < minScore) {
            return false;
        }
        return isTargetCompany(companyName) && isEntryLevelTitle(title) && isTechRole(title, description);
    }

    public boolean isTargetCompany(String companyName) {
        String normalized = normalize(companyName);
        return companyPatterns.stream().anyMatch(p -> p.matcher(normalized).find());
    }

    public boolean isEntryLevelTitle(String title) {
        String normalized = normalize(title);
        if (excludePatterns.stream().anyMatch(p -> p.matcher(normalized).find())) {
            return false;
        }
        return titlePatterns.stream().anyMatch(p -> p.matcher(normalized).find());
    }

    public boolean isTechRole(String title, String description) {
        String normalizedTitle = normalize(title);
        if (TECH_TITLE.matcher(normalizedTitle).find()) {
            return true;
        }
        String normalizedDescription = normalize(description);
        if (normalizedDescription.isEmpty()) {
            return false;
        }
        long technologies = technologyPatterns.stream()
                .filter(p -> p.matcher(normalizedDescription).find())
                .count();
        if (technologies >= 2) {
            return true;
        }
        return GENERIC_PROGRAM_TITLE.matcher(normalizedTitle).find()
                && TECH_DESCRIPTION.matcher(normalizedDescription).find();
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}