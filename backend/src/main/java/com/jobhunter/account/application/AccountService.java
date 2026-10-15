package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuários. O dono (OWNER) é o usuário configurado em job-hunter.security.username; as rotinas em
 * segundo plano (coleta, avaliação) usam as configurações dele. Requisições da API usam o usuário
 * autenticado — com multiusuário, cada um terá as próprias configurações sem mudar a API.
 */
@Service
public class AccountService {

    private final AppUserRepository users;
    private final String ownerEmail;

    public AccountService(AppUserRepository users,
                          @Value("${job-hunter.security.username:admin}") String ownerEmail) {
        this.users = users;
        this.ownerEmail = AppUser.normalizeEmail(ownerEmail);
    }

    @Transactional
    public AppUser owner() {
        return users.findByEmail(ownerEmail)
                .or(() -> users.findFirstByRoleOrderByCreatedAtAsc(AppUser.Role.OWNER))
                .orElseGet(() -> users.save(new AppUser(ownerEmail, null, AppUser.Role.OWNER)));
    }

    /** Usuário da requisição atual (cria o registro no primeiro acesso). Sem autenticação, o dono. */
    @Transactional
    public AppUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null
                || "anonymousUser".equals(auth.getName())) {
            return owner();
        }
        String email = AppUser.normalizeEmail(auth.getName());
        if (email.equals(ownerEmail)) {
            return owner();
        }
        return users.findByEmail(email).orElseGet(() -> users.save(new AppUser(email, null, AppUser.Role.USER)));
    }
}
