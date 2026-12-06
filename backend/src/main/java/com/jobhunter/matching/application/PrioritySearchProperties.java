package com.jobhunter.matching.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "job-hunter.priority-search")
public record PrioritySearchProperties(
        Boolean enabled,
        List<String> companies,
        List<String> titlePatterns,
        List<String> excludePatterns,
        Integer maxAgeDays,
        Integer minScore
) {
    public static final List<String> DEFAULT_COMPANIES = List.of(
            "Santander", "F1RST", "Mercado Livre", "Mercado Libre", "Mercado Pago",
            "Mastercard", "Visa", "Nubank", "Nu Pagamentos", "Itau", "BTG",
            "Google", "Microsoft", "Amazon", "AWS");

    public static final List<String> DEFAULT_TITLE_PATTERNS = List.of(
            "\\btrainee\\b",
            "\\bgraduate\\b",
            "\\bearly[\\s-]?careers?\\b",
            "\\bnew[\\s-]?grad(uate)?s?\\b",
            "\\bsde[\\s-]*(i|1)\\b",
            "\\bengineer\\s+(i|1)\\b",
            "\\bengenheir\\w*(\\(a\\))?\\s+de\\s+\\w+\\s+(i|1)\\b",
            "^(?=.*\\b(junior|jr)\\b)(?=.*\\b(analista|analyst|anl|engenheir\\w*|engineer\\w*|engenharia"
                    + "|desenvolvedor\\w*|developer|dev|cientista|scientist|programador\\w*|sde)\\b)");

    public static final List<String> DEFAULT_EXCLUDE_PATTERNS = List.of(
            "\\b(estagi\\w*|intern|internship|aprendiz|apprentice)\\b",
            "\\b(senior|sr|pleno|staff|principal|lead|manager|gerente|coordenador\\w*|especialista|specialist)\\b",
            "\\b(ii|iii|iv)\\b");

    public PrioritySearchProperties {
        if (enabled == null) {
            enabled = true;
        }
        if (companies == null || companies.isEmpty()) {
            companies = DEFAULT_COMPANIES;
        }
        if (titlePatterns == null || titlePatterns.isEmpty()) {
            titlePatterns = DEFAULT_TITLE_PATTERNS;
        }
        if (excludePatterns == null) {
            excludePatterns = DEFAULT_EXCLUDE_PATTERNS;
        }
        if (maxAgeDays == null || maxAgeDays < 1) {
            maxAgeDays = 30;
        }
        if (minScore == null) {
            minScore = 60;
        }
    }
}
