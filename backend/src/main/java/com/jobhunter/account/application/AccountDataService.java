package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.shared.audit.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Direitos do titular (LGPD art. 18): exportar todos os dados da conta e excluir a conta.
 *
 * <p>As vagas são públicas e globais (não são dados do usuário) e continuam; o que é dele — perfil, currículos,
 * configurações, candidaturas, rótulos, estados, avaliações e notificações — sai junto com a conta.
 */
@Service
public class AccountDataService {

    private static final Logger log = LoggerFactory.getLogger(AccountDataService.class);
    private static final String PROFILE_IDS = "(SELECT id FROM candidate_profiles WHERE user_id = ?)";
    private static final String APPLICATION_IDS = "(SELECT id FROM applications WHERE user_id = ?)";

    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    private final PasswordEncoder encoder;
    private final UserSettingsService settings;
    private final AuditService audit;

    public AccountDataService(JdbcTemplate jdbc, AccountService accounts, PasswordEncoder encoder,
                              UserSettingsService settings, AuditService audit) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.encoder = encoder;
        this.settings = settings;
        this.audit = audit;
    }

    /** Tudo o que a conta guarda, legível (sem hash de senha nem identificador do Google). */
    @Transactional(readOnly = true)
    public Map<String, Object> export(AppUser user) {
        UUID id = user.getId();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", Instant.now());
        data.put("account", rows("""
                SELECT id, email, display_name, role, created_at, last_login_at, email_verified, terms_version, terms_accepted_at,
                       CASE WHEN google_subject IS NULL THEN FALSE ELSE TRUE END AS google_linked,
                       CASE WHEN password_hash IS NULL THEN FALSE ELSE TRUE END AS has_password
                FROM app_users WHERE id = ?""", id).stream().findFirst().orElse(Map.of()));
        data.put("settings", rows("SELECT * FROM user_settings WHERE user_id = ?", id));
        data.put("profile", rows("SELECT * FROM candidate_profiles WHERE user_id = ?", id));
        data.put("skills", rows("SELECT * FROM skills WHERE profile_id IN " + PROFILE_IDS, id));
        data.put("experiences", rows("SELECT * FROM work_experiences WHERE profile_id IN " + PROFILE_IDS, id));
        data.put("resumes", rows("SELECT * FROM resumes WHERE profile_id IN " + PROFILE_IDS, id));
        data.put("applications", rows("SELECT * FROM applications WHERE user_id = ?", id));
        data.put("applicationEvents", rows("SELECT * FROM application_events WHERE application_id IN "
                + APPLICATION_IDS + " ORDER BY occurred_at", id));
        data.put("feedback", rows("""
                SELECT f.*, j.title AS job_title FROM user_feedback f LEFT JOIN jobs j ON j.id = f.job_id
                WHERE f.user_id = ?""", id));
        data.put("jobStates", rows("""
                SELECT s.*, j.title AS job_title, j.apply_url FROM user_job_states s LEFT JOIN jobs j ON j.id = s.job_id
                WHERE s.user_id = ?""", id));
        data.put("jobEvaluations", rows("""
                SELECT m.job_id, j.title AS job_title, m.score, m.devsecops_score, m.visible, m.hidden_reason,
                       m.urgent, m.calculated_at
                FROM user_job_matches m LEFT JOIN jobs j ON j.id = m.job_id WHERE m.user_id = ?""", id));
        data.put("notifications", rows("""
                SELECT id, job_id, channel, kind, status, message, created_at, delivered_at
                FROM notifications WHERE user_id = ? ORDER BY created_at""", id));
        audit.record("ACCOUNT_EXPORTED", "AppUser", id, null);
        return data;
    }

    /**
     * Exclui a conta e todos os dados dela. Exige digitar o e-mail e, se a conta tiver senha, a senha atual.
     * O dono da instância não pode se excluir (a instância ficaria sem administrador).
     */
    @Transactional
    public void delete(AppUser user, String confirmEmail, String password) {
        if (user.getRole() == AppUser.Role.OWNER) {
            throw new IllegalArgumentException("O dono da instância não pode excluir a própria conta");
        }
        if (confirmEmail == null || !AppUser.normalizeEmail(confirmEmail).equals(user.getEmail())) {
            throw new IllegalArgumentException("Digite o seu e-mail para confirmar a exclusão");
        }
        String hash = jdbc.queryForList("SELECT password_hash FROM app_users WHERE id = ?", String.class, user.getId())
                .stream().findFirst().orElse(null);
        if (hash != null && (password == null || !encoder.matches(password, hash))) {
            throw new IllegalArgumentException("Senha incorreta");
        }

        UUID id = user.getId();
        int rows = 0;
        rows += jdbc.update("DELETE FROM application_events WHERE application_id IN " + APPLICATION_IDS, id);
        rows += jdbc.update("DELETE FROM applications WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM skills WHERE profile_id IN " + PROFILE_IDS, id);
        rows += jdbc.update("DELETE FROM work_experiences WHERE profile_id IN " + PROFILE_IDS, id);
        rows += jdbc.update("DELETE FROM resumes WHERE profile_id IN " + PROFILE_IDS, id);
        rows += jdbc.update("DELETE FROM candidate_profiles WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM job_matches WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM notifications WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM user_feedback WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM user_job_matches WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM user_job_states WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ?", id);
        rows += jdbc.update("DELETE FROM user_settings WHERE user_id = ?", id);
        // O registro de auditoria fica (sem o e-mail): prova que a exclusão foi feita a pedido do titular
        jdbc.update("UPDATE audit_log SET details = NULL WHERE entity_type = 'AppUser' AND entity_id = ?", id.toString());
        rows += jdbc.update("DELETE FROM app_users WHERE id = ?", id);

        accounts.markDeleted(user.getEmail());
        settings.invalidate(id);
        audit.record("ACCOUNT_DELETED", "AppUser", id, null);
        log.info("Conta {} excluída a pedido do titular ({} registros removidos)", id, rows);
    }

    private List<Map<String, Object>> rows(String sql, UUID id) {
        int params = (int) sql.chars().filter(c -> c == '?').count();
        Object[] args = new Object[params];
        java.util.Arrays.fill(args, id);
        return jdbc.queryForList(sql, args).stream().map(AccountDataService::clean).toList();
    }

    /** Chaves em minúsculas (o H2 devolve em maiúsculas) e sem binários. */
    private static Map<String, Object> clean(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((k, v) -> {
            if (!(v instanceof byte[])) {
                out.put(k.toLowerCase(Locale.ROOT), v);
            }
        });
        return out;
    }
}
