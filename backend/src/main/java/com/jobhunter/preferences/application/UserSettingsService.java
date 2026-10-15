package com.jobhunter.preferences.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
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

/**
 * Configurações de vagas por usuário. As rotinas em segundo plano (coleta e avaliação) usam as regras
 * do dono ({@link #ownerPreferences()}, em cache); a API usa as do usuário autenticado.
 */
@Service
public class UserSettingsService {

    private final UserSettingsRepository settings;
    private final AccountService accounts;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final JobApplicationRepository applications;
    private final ApplicationEventPublisher events;
    private final AuditService audit;

    private volatile JobPreferences ownerCache;

    public UserSettingsService(UserSettingsRepository settings, AccountService accounts, JobRepository jobs,
                               CompanyRepository companies, JobApplicationRepository applications,
                               ApplicationEventPublisher events, AuditService audit) {
        this.settings = settings;
        this.accounts = accounts;
        this.jobs = jobs;
        this.companies = companies;
        this.applications = applications;
        this.events = events;
        this.audit = audit;
    }

    /** Regras usadas na avaliação das vagas (dono da instância). */
    public JobPreferences ownerPreferences() {
        JobPreferences cached = ownerCache;
        if (cached == null) {
            cached = getOrCreate(accounts.owner()).toPreferences();
            ownerCache = cached;
        }
        return cached;
    }

    /** Descarta o cache (a reavaliação chama isto depois do commit das novas regras). */
    public void invalidate() {
        ownerCache = null;
    }

    @Transactional
    public SettingsView current() {
        UserSettings s = getOrCreate(accounts.current());
        return new SettingsView(s.toPreferences(), s.getVersion(), s.getUpdatedAt());
    }

    @Transactional
    public SettingsView update(SettingsDtos.SettingsRequest request) {
        AppUser user = accounts.current();
        UserSettings s = getOrCreate(user);
        JobPreferences proposed = request.toPreferences(s.getVersion());
        s.apply(proposed);
        settings.save(s);
        boolean owner = user.getId().equals(accounts.owner().getId());
        if (owner) {
            ownerCache = null;
        }
        audit.record("SETTINGS_UPDATED", "UserSettings", s.getId(), "versão " + s.getVersion());
        events.publishEvent(new SettingsChangedEvent(user.getId(), s.getVersion(), owner));
        return new SettingsView(s.toPreferences(), s.getVersion(), s.getUpdatedAt());
    }

    /** Simula as regras propostas sobre as vagas já coletadas (descartadas ficam de fora), sem gravar nada. */
    @Transactional(readOnly = true)
    public Preview preview(SettingsDtos.SettingsRequest request) {
        JobPreferences proposed = request.toPreferences(0);
        Map<UUID, String> companyNames = new HashMap<>();
        companies.findAll().forEach(c -> companyNames.put(c.getId(), c.getName()));
        Set<UUID> applied = new HashSet<>();
        applications.findAll().forEach(a -> {
            if (a.getJobId() != null) applied.add(a.getJobId());
        });

        int evaluated = 0, currentlyVisible = 0, visible = 0;
        Map<JobPreferenceFilter.Rule, Integer> byRule = new EnumMap<>(JobPreferenceFilter.Rule.class);
        List<String> examples = new ArrayList<>();
        for (Job job : jobs.findAll()) {
            if (job.isDiscarded()) continue;
            evaluated++;
            if (!job.isArchived()) currentlyVisible++;
            JobPreferenceFilter.Result result = JobPreferenceFilter.evaluate(job, companyNames.get(job.getCompanyId()), proposed);
            if (result.passes() || job.isFavorite() || applied.contains(job.getId())) {
                visible++;
                continue;
            }
            result.rejections().forEach(r -> byRule.merge(r.rule(), 1, Integer::sum));
            if (!job.isArchived() && examples.size() < 8) {
                examples.add(job.getTitle() + " — " + result.reason());
            }
        }
        return new Preview(evaluated, currentlyVisible, visible, evaluated - visible, byRule, examples);
    }

    @Transactional
    public UserSettings getOrCreate(AppUser user) {
        return settings.findByUserId(user.getId())
                .orElseGet(() -> settings.save(new UserSettings(user.getId(), JobPreferences.defaults())));
    }

    /** Nome da empresa (para a regra de empresas excluídas). */
    public static String companyName(Company company) {
        return company == null ? null : company.getName();
    }
}
