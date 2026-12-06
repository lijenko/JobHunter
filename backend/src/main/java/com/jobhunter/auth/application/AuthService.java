package com.jobhunter.auth.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import com.jobhunter.auth.domain.PasswordResetToken;
import com.jobhunter.auth.infrastructure.PasswordResetTokenRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.util.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Contas com e-mail e senha (BCrypt) e com Google. Cadastro opcionalmente fechado por código de convite;
 * redefinição de senha por token de uso único (só o hash é guardado) sem revelar se o e-mail existe.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Conta já existe (HTTP 409). */
    public static class EmailInUseException extends RuntimeException {
        public EmailInUseException() {
            super("Já existe uma conta com este e-mail. Entre com sua senha ou use “Esqueci minha senha”.");
        }
    }

    private final AppUserRepository users;
    private final AccountService accounts;
    private final PasswordEncoder encoder;
    private final PasswordResetTokenRepository tokens;
    private final PasswordResetNotifier notifier;
    private final AuthProperties properties;
    private final AuditService audit;

    public AuthService(AppUserRepository users, AccountService accounts, PasswordEncoder encoder,
                       PasswordResetTokenRepository tokens, PasswordResetNotifier notifier,
                       AuthProperties properties, AuditService audit) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
        this.tokens = tokens;
        this.notifier = notifier;
        this.properties = properties;
        this.audit = audit;
    }

    @Transactional
    public AppUser register(String email, String password, String displayName, String inviteCode, boolean acceptTerms) {
        if (!properties.registrationEnabled()) {
            throw new IllegalArgumentException("Cadastro fechado nesta instância");
        }
        if (!acceptTerms) {
            throw new IllegalArgumentException("Para criar a conta, aceite os termos de uso e a política de privacidade");
        }
        if (properties.inviteRequired() && !properties.inviteCode().equals(inviteCode == null ? null : inviteCode.trim())) {
            throw new IllegalArgumentException("Código de convite inválido");
        }
        String normalized = validEmail(email);
        validatePassword(password, normalized);
        if (users.findByEmail(normalized).isPresent()) {
            throw new EmailInUseException();
        }
        AppUser user = new AppUser(normalized, blankToNull(displayName),
                normalized.equals(accounts.ownerEmail()) ? AppUser.Role.OWNER : AppUser.Role.USER);
        user.setPasswordHash(encoder.encode(password));
        user.acceptTerms(AppUser.CURRENT_TERMS_VERSION);
        users.save(user);
        accounts.forgetDeleted(normalized);
        audit.record("ACCOUNT_CREATED", "AppUser", user.getId(), normalized);
        return user;
    }

    /** Sempre "aceita" (não revela se o e-mail existe); só gera e envia o link quando a conta existe. */
    @Transactional
    public void requestPasswordReset(String email) {
        Optional<AppUser> user = accounts.findByEmail(email == null ? "" : email);
        if (user.isEmpty() || !user.get().isEnabled()) {
            return;
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        tokens.invalidateAll(user.get().getId(), Instant.now());
        tokens.save(new PasswordResetToken(user.get().getId(), HashUtil.sha256(token),
                Instant.now().plus(Duration.ofMinutes(properties.resetTokenMinutes()))));
        audit.record("PASSWORD_RESET_REQUESTED", "AppUser", user.get().getId(), null);
        notifier.send(user.get(), properties.appBaseUrl() + "/app/#/reset-password?token=" + token);
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordResetToken stored = tokens.findByTokenHash(HashUtil.sha256(token == null ? "" : token))
                .filter(t -> t.isUsable(Instant.now()))
                .orElseThrow(() -> new IllegalArgumentException("Link de redefinição inválido ou expirado"));
        AppUser user = users.findById(stored.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("Link de redefinição inválido ou expirado"));
        validatePassword(newPassword, user.getEmail());
        user.setPasswordHash(encoder.encode(newPassword));
        users.save(user);
        stored.markUsed();
        tokens.save(stored);
        tokens.invalidateAll(user.getId(), Instant.now());
        audit.record("PASSWORD_RESET", "AppUser", user.getId(), null);
    }

    @Transactional
    public void changePassword(AppUser user, String currentPassword, String newPassword) {
        AppUser stored = users.findById(user.getId()).orElseThrow();
        if (stored.getPasswordHash() != null
                && (currentPassword == null || !encoder.matches(currentPassword, stored.getPasswordHash()))) {
            throw new IllegalArgumentException("Senha atual incorreta");
        }
        validatePassword(newPassword, stored.getEmail());
        stored.setPasswordHash(encoder.encode(newPassword));
        users.save(stored);
        audit.record("PASSWORD_CHANGED", "AppUser", stored.getId(), null);
    }

    /**
     * Senha do dono vem de ADMIN_PASSWORD (fonte da verdade: trocar a variável troca a senha). Sem a
     * variável e sem senha cadastrada, gera uma senha aleatória e mostra no log uma única vez.
     */
    @Transactional
    public void syncOwnerPassword(String adminPassword) {
        AppUser owner = accounts.owner();
        if (adminPassword != null && !adminPassword.isBlank()) {
            if (owner.getPasswordHash() == null || !encoder.matches(adminPassword, owner.getPasswordHash())) {
                owner.setPasswordHash(encoder.encode(adminPassword));
                owner.setEmailVerified(true);
                users.save(owner);
                log.info("Senha do usuário dono ({}) definida a partir de ADMIN_PASSWORD.", owner.getEmail());
            }
        } else if (owner.getPasswordHash() == null) {
            String generated = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(12));
            owner.setPasswordHash(encoder.encode(generated));
            users.save(owner);
            log.warn("Nenhuma senha configurada (ADMIN_PASSWORD) para {}. Senha gerada (troque-a): {}",
                    owner.getEmail(), generated);
        }
    }

    /**
     * Login com Google: acha a conta pelo "sub" do Google; senão vincula a conta existente com o mesmo
     * e-mail (só se o Google confirmou o e-mail); senão cria uma conta nova (respeitando o cadastro fechado
     * e o convite — com convite obrigatório, só contas já existentes entram pelo Google).
     */
    @Transactional
    public AppUser loginWithGoogle(String subject, String email, boolean emailVerified, String name) {
        Optional<AppUser> bySubject = users.findByGoogleSubject(subject);
        if (bySubject.isPresent()) {
            return touchLogin(bySubject.get());
        }
        if (email == null || !emailVerified) {
            throw new IllegalArgumentException("O Google não confirmou o e-mail desta conta");
        }
        String normalized = AppUser.normalizeEmail(email);
        Optional<AppUser> byEmail = users.findByEmail(normalized);
        if (byEmail.isPresent()) {
            AppUser user = byEmail.get();
            user.setGoogleSubject(subject);
            user.setEmailVerified(true);
            audit.record("GOOGLE_LINKED", "AppUser", user.getId(), normalized);
            return touchLogin(users.save(user));
        }
        if (!properties.registrationEnabled() || properties.inviteRequired()) {
            throw new IllegalArgumentException("Cadastro por convite: crie a conta com o código antes de entrar com o Google");
        }
        AppUser user = new AppUser(normalized, blankToNull(name),
                normalized.equals(accounts.ownerEmail()) ? AppUser.Role.OWNER : AppUser.Role.USER);
        user.setGoogleSubject(subject);
        user.setEmailVerified(true);
        audit.record("ACCOUNT_CREATED", "AppUser", user.getId(), normalized + " (Google)");
        return touchLogin(users.save(user));
    }

    @Transactional
    public void recordLogin(String email) {
        accounts.findByEmail(email).ifPresent(this::touchLogin);
    }

    private AppUser touchLogin(AppUser user) {
        user.markLogin();
        return users.save(user);
    }

    private String validEmail(String email) {
        String normalized = AppUser.normalizeEmail(email);
        if (normalized == null || normalized.length() > 200 || !EMAIL.matcher(normalized).matches()) {
            throw new IllegalArgumentException("E-mail inválido");
        }
        return normalized;
    }

    private void validatePassword(String password, String email) {
        if (password == null || password.length() < properties.minPasswordLength()) {
            throw new IllegalArgumentException("A senha precisa ter ao menos " + properties.minPasswordLength() + " caracteres");
        }
        if (password.length() > 128) {
            throw new IllegalArgumentException("A senha pode ter no máximo 128 caracteres");
        }
        if (email != null && password.toLowerCase(Locale.ROOT).contains(email.split("@")[0].toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("A senha não pode conter o seu e-mail");
        }
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
