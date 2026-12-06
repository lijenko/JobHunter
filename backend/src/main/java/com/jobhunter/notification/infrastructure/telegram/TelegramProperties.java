package com.jobhunter.notification.infrastructure.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "job-hunter.notifications.telegram")
public record TelegramProperties(
        boolean enabled,
        String botToken,
        String chatId
) {
}

