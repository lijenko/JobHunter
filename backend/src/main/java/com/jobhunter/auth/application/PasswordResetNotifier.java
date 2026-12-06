package com.jobhunter.auth.application;

import com.jobhunter.account.domain.AppUser;

/** Entrega o link de redefinição de senha ao usuário (e-mail via SMTP; sem SMTP, log em desenvolvimento). */
public interface PasswordResetNotifier {

    void send(AppUser user, String resetLink);
}
