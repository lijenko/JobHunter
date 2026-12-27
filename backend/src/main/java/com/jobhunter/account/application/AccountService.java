package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AccountService {
    private final AppUserRepository users;
    private final String ownerEmail;
    private final TransactionTemplate newTransaction;
    private volatile UUID ownerId;
    private final Set<String> deletedEmails = ConcurrentHashMap.newKeySet();

    public AccountService(AppUserRepository users, PlatformTransactionManager transactionManager,
                          @Value("${job-hunter.security.username:admin}") String ownerEmail) {
        this.users = users;
        this.ownerEmail = AppUser.normalizeEmail(ownerEmail);
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public String ownerEmail() {
        return ownerEmail;
    }

    public AppUser owner() {
        UUID id = ownerId;
        if (id != null) {
            Optional<AppUser> cached = users.findById(id);
            if (cached.isPresent()) {
                return cached.get();
            }
        }
        AppUser owner = users.findByEmail(ownerEmail)
                .or(() -> users.findFirstByRoleOrderByCreatedAtAsc(AppUser.Role.OWNER))
                .orElseGet(() -> create(ownerEmail, AppUser.Role.OWNER));
        ownerId = owner.getId();
        return owner;
    }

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
        return users.findByEmail(email).orElseGet(() -> {
            if (deletedEmails.contains(email)) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Conta excluída");
            }
            return create(email, AppUser.Role.USER);
        });
    }

    public void markDeleted(String email) {
        deletedEmails.add(AppUser.normalizeEmail(email));
    }

    public void forgetDeleted(String email) {
        deletedEmails.remove(AppUser.normalizeEmail(email));
    }

    public Optional<AppUser> findById(UUID id) {
        return users.findById(id);
    }

    public void acceptTerms(AppUser user, String version) {
        if (!AppUser.CURRENT_TERMS_VERSION.equals(version)) {
            throw new IllegalArgumentException("Versão dos termos desatualizada: recarregue a página");
        }
        AppUser stored = users.findById(user.getId()).orElseThrow();
        stored.acceptTerms(version);
        users.save(stored);
    }

    public Optional<AppUser> findByEmail(String email) {
        return users.findByEmail(AppUser.normalizeEmail(email));
    }

    private AppUser create(String email, AppUser.Role role) {
        try {
            return newTransaction.execute(tx -> users.saveAndFlush(new AppUser(email, null, role)));
        } catch (DataIntegrityViolationException alreadyCreated) {
            return users.findByEmail(email).orElseThrow(() -> alreadyCreated);
        }
    }
}