package com.jobhunter.account.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

/**
 * Usuários. O dono (OWNER) é o usuário configurado em job-hunter.security.username; rotinas sem usuário
 * autenticado usam o dono. Requisições usam o usuário autenticado.
 *
 * <p>A criação do usuário roda numa transação própria e tolera corrida (duas threads criando o mesmo e-mail
 * no startup ou no primeiro acesso): a segunda relê o registro criado pela primeira.</p>
 */
@Service
public class AccountService {

    private final AppUserRepository users;
    private final String ownerEmail;
    private final TransactionTemplate newTransaction;
    private volatile UUID ownerId;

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

    /** Usuário da requisição atual (cria o registro no primeiro acesso). Sem autenticação, o dono. */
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
        return users.findByEmail(email).orElseGet(() -> create(email, AppUser.Role.USER));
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