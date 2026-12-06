package com.jobhunter.auth.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "job-hunter.auth")
public record AuthProperties(
        Boolean registrationEnabled,
        String inviteCode,
        Integer minPasswordLength,
        Integer resetTokenMinutes,
        Boolean logResetLinks,
        String appBaseUrl,
        Integer maxAttempts,
        Integer attemptWindowMinutes,
        String googleClientId,
        String googleClientSecret
) {
    public AuthProperties {
        if (registrationEnabled == null) registrationEnabled = true;
        if (minPasswordLength == null || minPasswordLength < 8) minPasswordLength = 10;
        if (resetTokenMinutes == null || resetTokenMinutes < 5) resetTokenMinutes = 30;
        if (logResetLinks == null) logResetLinks = false;
        if (appBaseUrl == null || appBaseUrl.isBlank()) appBaseUrl = "http://localhost:8080";
        if (maxAttempts == null || maxAttempts < 3) maxAttempts = 10;
        if (attemptWindowMinutes == null || attemptWindowMinutes < 1) attemptWindowMinutes = 15;
    }

    public boolean inviteRequired() {
        return inviteCode != null && !inviteCode.isBlank();
    }

    public boolean googleEnabled() {
        return googleClientId != null && !googleClientId.isBlank()
                && googleClientSecret != null && !googleClientSecret.isBlank();
    }

    @Override
    public String toString() {
        return "AuthProperties[registrationEnabled=" + registrationEnabled + ", inviteRequired=" + inviteRequired()
                + ", googleEnabled=" + googleEnabled() + "]";
    }
}
