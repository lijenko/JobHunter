package com.jobhunter.matching.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Perfil de filtros do usuário, configurável via application.yml.
 */
@ConfigurationProperties(prefix = "job-hunter.profile")
public record MatchProfileProperties(
        List<String> desiredTechnologies,
        List<String> desiredRoles,
        List<String> desiredLocations,
        List<String> negativeKeywords,
        List<String> nonTechKeywords
) {
    public MatchProfileProperties {
        if (desiredTechnologies == null) desiredTechnologies = List.of();
        if (desiredRoles == null) desiredRoles = List.of();
        if (desiredLocations == null) desiredLocations = List.of();
        if (negativeKeywords == null) negativeKeywords = List.of();
        if (nonTechKeywords == null) nonTechKeywords = List.of();
    }
}

