package com.jobhunter.account.presentation;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.auth.application.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

/** Usuário autenticado (o frontend usa para saber quem está logado) e troca de senha. */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final AccountService accounts;
    private final AuthService auth;
    private final com.jobhunter.account.application.AccountDataService data;

    public MeController(AccountService accounts, AuthService auth,
                        com.jobhunter.account.application.AccountDataService data) {
        this.accounts = accounts;
        this.auth = auth;
        this.data = data;
    }

    @GetMapping
    public Me me() {
        AppUser user = accounts.current();
        return new Me(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name(),
                user.getPasswordHash() != null, user.getGoogleSubject() != null, user.getLastLoginAt(),
                user.hasAcceptedCurrentTerms(), AppUser.CURRENT_TERMS_VERSION, user.getTermsAcceptedAt());
    }

    public record PasswordChange(@Size(max = 128) String currentPassword, @NotBlank @Size(max = 128) String newPassword) {
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody PasswordChange request) {
        auth.changePassword(accounts.current(), request.currentPassword(), request.newPassword());
    }

    public record Me(UUID id, String email, String displayName, String role, boolean hasPassword,
                     boolean googleLinked, Instant lastLoginAt, boolean termsAccepted, String termsVersion,
                     Instant termsAcceptedAt) {
    }

    public record TermsAcceptance(@NotBlank @Size(max = 20) String version) {
    }

    /** Aceite dos termos de uso e da política de privacidade (contas antigas e criadas pelo Google). */
    @PostMapping("/terms")
    public Me acceptTerms(@Valid @RequestBody TermsAcceptance request) {
        accounts.acceptTerms(accounts.current(), request.version());
        return me();
    }

    /** Baixa todos os dados da conta (LGPD: acesso e portabilidade). */
    @GetMapping("/export")
    public org.springframework.http.ResponseEntity<java.util.Map<String, Object>> export() {
        String file = "headhunter-meus-dados-" + java.time.LocalDate.now() + ".json";
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .body(data.export(accounts.current()));
    }

    public record DeleteAccount(@Size(max = 200) String confirmEmail, @Size(max = 128) String password) {
    }

    /** Exclui a conta e todos os dados dela (LGPD: eliminação) e encerra a sessão. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Valid @RequestBody DeleteAccount request, jakarta.servlet.http.HttpServletRequest http) {
        data.delete(accounts.current(), request.confirmEmail(), request.password());
        var session = http.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
}