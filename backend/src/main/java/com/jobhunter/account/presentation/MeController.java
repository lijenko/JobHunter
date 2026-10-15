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

    public MeController(AccountService accounts, AuthService auth) {
        this.accounts = accounts;
        this.auth = auth;
    }

    @GetMapping
    public Me me() {
        AppUser user = accounts.current();
        return new Me(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name(),
                user.getPasswordHash() != null, user.getGoogleSubject() != null, user.getLastLoginAt());
    }

    public record PasswordChange(@Size(max = 128) String currentPassword, @NotBlank @Size(max = 128) String newPassword) {
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody PasswordChange request) {
        auth.changePassword(accounts.current(), request.currentPassword(), request.newPassword());
    }

    public record Me(UUID id, String email, String displayName, String role, boolean hasPassword,
                     boolean googleLinked, Instant lastLoginAt) {
    }
}