package com.jobhunter.auth.application;

import com.jobhunter.account.domain.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Enquanto não há e-mail transacional: em desenvolvimento ({@code job-hunter.auth.log-reset-links: true})
 * o link vai para o log; em produção nada é registrado (o link dá acesso à conta).
 */
@Component
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    private final AuthProperties properties;

    public LoggingPasswordResetNotifier(AuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public void send(AppUser user, String resetLink) {
        if (properties.logResetLinks()) {
            log.info("Redefinição de senha para {} (apenas desenvolvimento): {}", user.getEmail(), resetLink);
        } else {
            log.warn("Pedido de redefinição de senha para {}: configure um e-mail transacional "
                    + "(ou AUTH_LOG_RESET_LINKS=true em desenvolvimento) para entregar o link.", user.getEmail());
        }
    }
}
