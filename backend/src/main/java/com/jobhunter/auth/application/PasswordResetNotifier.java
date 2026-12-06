package com.jobhunter.auth.application;

import com.jobhunter.account.domain.AppUser;

public interface PasswordResetNotifier {
    void send(AppUser user, String resetLink);
}
