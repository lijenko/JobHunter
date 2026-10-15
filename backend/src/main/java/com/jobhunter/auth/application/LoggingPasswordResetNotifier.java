package com.jobhunter.auth.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.shared.mail.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Entrega o link de redefinição: por e-mail quando há SMTP ({@code MAIL_HOST}); sem e-mail, em desenvolvimento
 * ({@code job-hunter.auth.log-reset-links: true}) o link vai para o log; em produção nada é registrado (o link dá
 * acesso à conta). Assíncrono: o tempo de resposta não revela se o e-mail tem conta.
 */
@Component
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    private final AuthProperties properties;
    private final MailService mail;

    public LoggingPasswordResetNotifier(AuthProperties properties, MailService mail) {
        this.properties = properties;
        this.mail = mail;
    }

    @Async
    @Override
    public void send(AppUser user, String resetLink) {
        if (mail.isEnabled()) {
            try {
                mail.send(user.getEmail(), "Redefinição de senha — HeadHunter AI", """
                        Olá%s,

                        Recebemos um pedido para redefinir a senha da sua conta no HeadHunter AI.
                        Para criar uma nova senha, abra o link abaixo (válido por pouco tempo e uma única vez):

                        %s

                        Se não foi você, ignore este e-mail: sua senha continua a mesma.
                        """.formatted(user.getDisplayName() != null ? " " + user.getDisplayName() : "", resetLink));
                log.info("Link de redefinição de senha enviado por e-mail para a conta {}", user.getId());
            } catch (RuntimeException e) {
                log.warn("Falha ao enviar o e-mail de redefinição para a conta {}: {}", user.getId(), e.getMessage());
            }
            return;
        }
        if (properties.logResetLinks()) {
            log.info("Redefinição de senha para {} (apenas desenvolvimento): {}", user.getEmail(), resetLink);
        } else {
            log.warn("Pedido de redefinição de senha para {}: configure o e-mail transacional (MAIL_HOST) "
                    + "ou AUTH_LOG_RESET_LINKS=true em desenvolvimento para entregar o link.", user.getEmail());
        }
    }
}