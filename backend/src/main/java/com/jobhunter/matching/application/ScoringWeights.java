package com.jobhunter.matching.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Pesos configuráveis do score multicritério (job-hunter.matching.weights).
 * Se não somarem 100, são normalizados proporcionalmente.
 */
@ConfigurationProperties(prefix = "job-hunter.matching.weights")
public record ScoringWeights(
        Integer technical,
        Integer career,
        Integer seniority,
        Integer compensation,
        Integer company,
        Integer location
) {

    public static final ScoringWeights DEFAULT = new ScoringWeights(30, 25, 15, 15, 10, 5);

    public ScoringWeights {
        technical = nonNegative(technical, 30);
        career = nonNegative(career, 25);
        seniority = nonNegative(seniority, 15);
        compensation = nonNegative(compensation, 15);
        company = nonNegative(company, 10);
        location = nonNegative(location, 5);
    }

    private static Integer nonNegative(Integer value, int fallback) {
        return value == null || value < 0 ? fallback : value;
    }

    public int total() {
        return technical + career + seniority + compensation + company + location;
    }

    /** Peso efetivo em pontos (0-100) já normalizado. */
    public double points(int rawWeight) {
        int total = total();
        return total == 0 ? 0 : rawWeight * 100.0 / total;
    }
}
