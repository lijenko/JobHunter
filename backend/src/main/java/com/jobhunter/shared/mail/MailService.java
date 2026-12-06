package com.jobhunter.shared.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.Properties;

/**
 * E-mail transacional por SMTP (qualquer provedor: SES, SendGrid, Mailgun, Gmail...). Desligado sem
 * {@code MAIL_HOST}: aí quem chama decide o que fazer (ex.: logar o link de redefinição em desenvolvimento).
 */
@Component
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSenderImpl sender;
    private final String from;

    public MailService(MailProperties properties) {
        if (properties.host() == null || properties.host().isBlank()) {
            this.sender = null;
            this.from = null;
            return;
        }
        JavaMailSenderImpl impl = new JavaMailSenderImpl();
        impl.setHost(properties.host().trim());
        impl.setPort(properties.port() == null ? 587 : properties.port());
        boolean auth = properties.username() != null && !properties.username().isBlank();
        if (auth) {
            impl.setUsername(properties.username());
            impl.setPassword(properties.password());
        }
        Properties props = impl.getJavaMailProperties();
        props.put("mail.smtp.auth", String.valueOf(auth));
        props.put("mail.smtp.starttls.enable", String.valueOf(properties.starttls() == null || properties.starttls()));
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        impl.setDefaultEncoding("UTF-8");
        this.sender = impl;
        this.from = properties.from() != null && !properties.from().isBlank() ? properties.from().trim()
                : (auth ? properties.username() : "no-reply@localhost");
        log.info("E-mail transacional ligado (SMTP {}:{})", impl.getHost(), impl.getPort());
    }

    public boolean isEnabled() {
        return sender != null;
    }

    /** Envia texto simples. Lança {@link org.springframework.mail.MailException} se o servidor recusar. */
    public void send(String to, String subject, String text) {
        if (sender == null) {
            throw new IllegalStateException("E-mail transacional desligado (defina MAIL_HOST)");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.send(message);
    }
}
