package com.jobhunter.preferences.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.MatchProfile;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.preferences.application.SettingsDtos.Preview;
import com.jobhunter.preferences.application.SettingsDtos.SettingsView;
import com.jobhunter.preferences.domain.JobPreferences;
import com.jobhunter.preferences.domain.UserSettings;
import com.jobhunter.preferences.infrastructure.UserSettingsRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Configurações de vagas, uma por usuário. A avaliação de cada usuário usa as regras dele
 * ({@link #preferencesFor(UUID)}, em cache); a API usa as do usuário autenticado.
 */
@Service
public class UserSettingsService {

    private final UserSettingsRepository settings;
    private final AccountService accounts;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final JobApplicationRepository applications;
    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;
    private final MatchingService matching;
    private final ApplicationEventPublisher events;
    private final AuditService audit;

    private final Map<UUID, JobPreferences> cache = new ConcurrentHashMap<>();
    private final org.springframework.transaction.support.TransactionTemplate newTransaction;

    public UserSettingsService(UserSettingsRepository settings, AccountService accounts, JobRepository jobs,
                               CompanyRepository companies, JobApplicationRepository applications,
                               UserJobMatchRepository matches, UserJobStateRepository states, MatchingService matching,
                               ApplicationEventPublisher events, AuditService audit,
                               org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.newTransaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.settings = settings;
        this.accounts = accounts;
        this.jobs = jobs;
        this.companies = companies;
        this.applications = applications;
        this.matches = matches;
        this.states = states;
        this.matching = matching;
        this.events = events;
        this.audit = audit;
    }

    /** Regras de um usuário (em cache). */
    public JobPreferences preferencesFor(UUID userId) {
        return cache.computeIfAbsent(userId, id -> getOrCreate(id).toPreferences());
    }

    /** Regras do dono da instância. */
    public JobPreferences ownerPreferences() {
        return preferencesFor(accounts.owner().getId());
    }

    public void invalidate() {
        cache.clear();
    }

    public void invalidate(UUID userId) {
        cache.remove(userId);
    }

    /** Chat do Telegram e se o usuário quer receber notificações. */
    @Transactional
    public UserSettings channelFor(UUID userId) {
        return getOrCreate(userId);
    }

    @Transactional
    public SettingsView current() {
        return view(getOrCreate(accounts.current().getId()));
    }

    @Transactional
    public SettingsView update(SettingsDtos.SettingsRequest request) {
        AppUser user = accounts.current();
        UserSettings s = getOrCreate(user.getId());
        JobPreferences proposed = request.toPreferences(s.getVersion());
        s.setSensitiveConsent(request.sensitiveDataConsent());
        s.apply(proposed);
        s.setTelegramChatId(request.telegramChatId());
        if (request.notificationsEnabled() != null) {
            s.setNotificationsEnabled(request.notificationsEnabled());
        }
        if (request.digestEnabled() != null) {
            s.setDigestEnabled(request.digestEnabled());
        }
        if (request.digestHour() != null) {
            s.setDigestHour(request.digestHour());
        }
        settings.save(s);
        cache.remove(user.getId());
        audit.record("SETTINGS_UPDATED", "UserSettings", s.getId(), "versão " + s.getVersion());
        events.publishEvent(new SettingsChangedEvent(user.getId(), s.getVersion(), true));
        return view(s);
    }

    /**
     * Simula as regras propostas sobre as vagas já guardadas, com o score DESTE usuário (o salvo, ou
     * calculado na hora para vagas que ele ainda não tinha avaliado). Não grava nada.
     */
    @Transactional(readOnly = true)
    public Preview preview(SettingsDtos.SettingsRequest request) {
        AppUser user = accounts.current();
        JobPreferences proposed = request.toPreferences(0);
        MatchProfile profile = matching.currentProfile();
        Map<UUID, com.jobhunter.company.domain.Company> companyById = new HashMap<>();
        companies.findAll().forEach(c -> companyById.put(c.getId(), c));
        Set<UUID> applied = new HashSet<>();
        applications.findByUserIdAndJobIdNotNull(user.getId()).forEach(a -> applied.add(a.getJobId()));
        Map<UUID, UserJobMatch> stored = matches.findByUserId(user.getId()).stream()
                .collect(Collectors.toMap(UserJobMatch::getJobId, Function.identity()));
        Map<UUID, UserJobState> userStates = states.findByUserId(user.getId()).stream()
                .collect(Collectors.toMap(UserJobState::getJobId, Function.identity()));

        int evaluated = 0, currentlyVisible = 0, visible = 0;
        Map<JobPreferenceFilter.Rule, Integer> byRule = new EnumMap<>(JobPreferenceFilter.Rule.class);
        List<String> examples = new ArrayList<>();
        for (Job job : jobs.findAll()) {
            UserJobState state = userStates.get(job.getId());
            if (state != null && state.isDiscarded()) continue;
            evaluated++;
            UserJobMatch current = stored.get(job.getId());
            if (current != null && current.isVisible()) currentlyVisible++;
            var company = companyById.get(job.getCompanyId());
            String companyName = company == null ? null : company.getName();
            boolean pinned = (state != null && state.isFavorite()) || applied.contains(job.getId());

            JobPreferenceFilter.Result result = JobPreferenceFilter.hardRules(job, companyName, proposed);
            if (result.passes()) {
                int score = current != null ? current.getScore() : matching.score(job, company, profile).score();
                result = JobPreferenceFilter.evaluate(job, companyName, score, proposed);
            }
            if (result.passes() || pinned) {
                visible++;
                continue;
            }
            result.rejections().forEach(r -> byRule.merge(r.rule(), 1, Integer::sum));
            if (current != null && current.isVisible() && examples.size() < 8) {
                examples.add(job.getTitle() + " — " + result.reason());
            }
        }
        return new Preview(evaluated, currentlyVisible, visible, evaluated - visible, byRule, examples);
    }

    @Transactional
    public UserSettings getOrCreate(AppUser user) {
        return getOrCreate(user.getId());
    }

    @Transactional
    public UserSettings getOrCreate(UUID userId) {
        return settings.findByUserId(userId).orElseGet(() -> create(userId));
    }

    /** Cria numa transação própria; se outra thread criou antes (startup, 1º acesso), relê o registro dela. */
    private UserSettings create(UUID userId) {
        boolean owner = userId.equals(accounts.owner().getId());
        try {
            return newTransaction.execute(tx -> {
                UserSettings created = new UserSettings(userId,
                        owner ? JobPreferences.ownerInitial() : JobPreferences.defaults());
                if (owner) {
                    created.setSensitiveConsent(true);
                }
                return settings.saveAndFlush(created);
            });
        } catch (org.springframework.dao.DataIntegrityViolationException alreadyCreated) {
            return settings.findByUserId(userId).orElseThrow(() -> alreadyCreated);
        }
    }

    private static SettingsView view(UserSettings s) {
        return new SettingsView(s.toPreferences(), s.getVersion(), s.getUpdatedAt(), s.getSensitiveConsentAt(),
                s.getTelegramChatId(), s.isNotificationsEnabled(), s.isDigestEnabled(), s.getDigestHour());
    }
}