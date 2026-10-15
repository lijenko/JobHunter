package com.jobhunter.shared.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** SMTP do e-mail transacional ({@code job-hunter.mail.*}; vazio = desligado). */
@ConfigurationProperties(prefix = "job-hunter.mail")
public record MailProperties(String host, Integer port, String username, String password, String from,
                             Boolean starttls) {
}
