package com.jobhunter.shared.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "job-hunter.mail")
public record MailProperties(String host, Integer port, String username, String password, String from,
                             Boolean starttls) {
}
