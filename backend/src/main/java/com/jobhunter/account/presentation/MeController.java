package com.jobhunter.account.presentation;

import com.jobhunter.account.application.AccountDataService;
import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.auth.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {
    private final AccountService accounts;
    private final AuthService auth;
    private final AccountDataService data;

    public MeController(AccountService accounts, AuthService auth,
                        AccountDataService data) {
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

    @PostMapping("/terms")
    public Me acceptTerms(@Valid @RequestBody TermsAcceptance request) {
        accounts.acceptTerms(accounts.current(), request.version());
        return me();
    }

    @GetMapping("/export")
    public ResponseEntity<Map<String, Object>> export() {
        String file = "headhunter-meus-dados-" + LocalDate.now() + ".json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .body(data.export(accounts.current()));
    }

    public record DeleteAccount(@Size(max = 200) String confirmEmail, @Size(max = 128) String password) {
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Valid @RequestBody DeleteAccount request, HttpServletRequest http) {
        data.delete(accounts.current(), request.confirmEmail(), request.password());
        var session = http.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }
}