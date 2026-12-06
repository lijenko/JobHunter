package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.profile.infrastructure.CandidateProfileRepository;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Startup: garante o usuário dono e as configurações dele e vincula a ele os dados de antes do multiusuário:
 * perfil e candidaturas sem dono, notificações e histórico de avaliações, e o estado individual que ficava
 * em colunas de {@code jobs} (favorita, descartada, notificada) — copiado para {@code user_job_states} uma
 * única vez (as colunas antigas são zeradas depois da cópia). Roda depois do ProfileSeeder.
 */
@Component
@Order(2)
public class AccountBootstrap implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountBootstrap.class);

    private final AccountService accounts;
    private final UserSettingsService settings;
    private final CandidateProfileRepository profiles;
    private final JobApplicationRepository applications;
    private final JdbcTemplate jdbc;

    public AccountBootstrap(AccountService accounts, UserSettingsService settings,
                            CandidateProfileRepository profiles, JobApplicationRepository applications, JdbcTemplate jdbc) {
        this.accounts = accounts;
        this.settings = settings;
        this.profiles = profiles;
        this.applications = applications;
        this.jdbc = jdbc;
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
        linked += jdbc.update("UPDATE notifications SET user_id = ?, channel = 'TELEGRAM', kind = 'NEW' WHERE user_id IS NULL",
                owner.getId());
        linked += jdbc.update("UPDATE job_matches SET user_id = ? WHERE user_id IS NULL", owner.getId());

        int moved = jdbc.update("""
                INSERT INTO user_job_states (user_id, job_id, favorite, discarded, seen_at, notified_at, updated_at)
                SELECT ?, j.id, j.favorite, j.discarded, NULL,
                       CASE WHEN j.notified = TRUE THEN CURRENT_TIMESTAMP ELSE NULL END, CURRENT_TIMESTAMP
                  FROM jobs j
                 WHERE (j.favorite = TRUE OR j.discarded = TRUE OR j.notified = TRUE)
                   AND NOT EXISTS (SELECT 1 FROM user_job_states s WHERE s.user_id = ? AND s.job_id = j.id)
                """, owner.getId(), owner.getId());
        if (moved > 0) {
            jdbc.update("UPDATE jobs SET favorite = FALSE, discarded = FALSE, notified = FALSE "
                    + "WHERE favorite = TRUE OR discarded = TRUE OR notified = TRUE");
        }
        if (linked + moved > 0) {
            log.info("Contas: {} registro(s) vinculados e {} estado(s) de vaga copiados para o usuário {}",
                    linked, moved, owner.getEmail());
        }
    }
}