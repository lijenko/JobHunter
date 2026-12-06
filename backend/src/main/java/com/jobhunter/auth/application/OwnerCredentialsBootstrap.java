package com.jobhunter.auth.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Startup: senha do usuário dono a partir de ADMIN_PASSWORD (ou gerada e mostrada uma vez no log). */
@Component
@Order(0)
public class OwnerCredentialsBootstrap implements CommandLineRunner {

    private final AuthService auth;
    private final String adminPassword;

    public OwnerCredentialsBootstrap(AuthService auth, @Value("${job-hunter.security.password:}") String adminPassword) {
        this.auth = auth;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        auth.syncOwnerPassword(adminPassword);
    }
}
