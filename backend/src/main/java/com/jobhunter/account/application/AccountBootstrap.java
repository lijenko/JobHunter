package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.profile.infrastructure.CandidateProfileRepository;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Startup: garante o usuário dono, as configurações dele e vincula a ele o perfil e as candidaturas
 * sem dono (dados criados antes da preparação para multiusuário). Roda depois do ProfileSeeder.
 */
@Component
@Order(2)
public class AccountBootstrap implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountBootstrap.class);

    private final AccountService accounts;
    private final UserSettingsService settings;
    private final CandidateProfileRepository profiles;
    private final JobApplicationRepository applications;

    public AccountBootstrap(AccountService accounts, UserSettingsService settings,
                            CandidateProfileRepository profiles, JobApplicationRepository applications) {
        this.accounts = accounts;
        this.settings = settings;
        this.profiles = profiles;
        this.applications = applications;
    }

    @Override
    @Transactional
    public void run(String... args) {
        AppUser owner = accounts.owner();
        settings.getOrCreate(owner);
        int linked = 0;
        for (var profile : profiles.findAll()) {
            if (profile.getUserId() == null) {
                profile.setUserId(owner.getId());
                profiles.save(profile);
                linked++;
            }
        }
        for (var application : applications.findAll()) {
            if (application.getUserId() == null) {
                application.setUserId(owner.getId());
                applications.save(application);
                linked++;
            }
        }
        if (linked > 0) {
            log.info("Contas: {} registro(s) vinculados ao usuário {}", linked, owner.getEmail());
        }
    }
}
