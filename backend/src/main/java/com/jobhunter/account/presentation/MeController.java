package com.jobhunter.account.presentation;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Usuário autenticado (o frontend usa para saber quem está logado). */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final AccountService accounts;

    public MeController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public Me me() {
        AppUser user = accounts.current();
        return new Me(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name());
    }

    public record Me(UUID id, String email, String displayName, String role) {
    }
}
