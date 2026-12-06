package com.jobhunter.personalization.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.feedback.application.FeedbackLearning;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.MatchProfile;
import com.jobhunter.matching.application.MatchProfileProvider;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.matching.application.PrioritySearchMatcher;
import com.jobhunter.matching.domain.JobMatch;
import com.jobhunter.matching.infrastructure.JobMatchRepository;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.preferences.application.JobPreferenceFilter;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.preferences.domain.JobPreferences;
import com.jobhunter.shared.util.HashUtil;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Avaliação POR USUÁRIO das vagas globais.
 *
 * <ol>
 *   <li><b>Pré-filtro barato</b> com as regras do usuário que não dependem do score (nível, local, área,
 *       afirmativas, termos, empresa). Reprovou e o usuário não marcou a vaga: nada é calculado nem gravado.</li>
 *   <li><b>Score</b> com o perfil do usuário e regra de score mínimo.</li>
 *   <li><b>Materialização</b> em {@code user_job_matches} (visível ou oculta com o motivo, urgência).</li>
 * </ol>
 * Assim não existe uma linha para cada par usuário × vaga — só para candidatas ou vagas marcadas
 * (favorita, descarte, candidatura). Histórico detalhado ({@code job_matches}) é gravado quando o resultado muda.
 */
@Service
public class PersonalizationService {

    private static final Logger log = LoggerFactory.getLogger(PersonalizationService.class);

    /** O que importa para cada usuário: perfil e regras. */
    public record UserContext(AppUser user, MatchProfile profile, JobPreferences preferences) {
    }

    /** Resultado da avaliação de uma vaga para um usuário ({@code result} nulo = reprovada no pré-filtro). */
    public record Outcome(UserContext context, MatchingService.MatchResult result, UserJobMatch match,
                          UserJobState state, boolean changed) {
        public boolean visible() {
            return match != null && match.isVisible();
        }
    }

    private final AppUserRepository users;
    private final MatchProfileProvider profiles;
    private final UserSettingsService settings;
    private final MatchingService matching;
    private final PrioritySearchMatcher priority;
    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;
    private final JobApplicationRepository applications;
    private final JobMatchRepository history;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final ObjectMapper objectMapper;
    private final FeedbackLearning learning;

    public PersonalizationService(AppUserRepository users, MatchProfileProvider profiles, UserSettingsService settings,
                                  MatchingService matching, PrioritySearchMatcher priority,
                                  UserJobMatchRepository matches, UserJobStateRepository states,
                                  JobApplicationRepository applications, JobMatchRepository history,
                                  JobRepository jobs, CompanyRepository companies, ObjectMapper objectMapper,
                                  FeedbackLearning learning) {
        this.learning = learning;
        this.users = users;
        this.profiles = profiles;
        this.settings = settings;
        this.matching = matching;
        this.priority = priority;
        this.matches = matches;
        this.states = states;
        this.applications = applications;
        this.history = history;
        this.jobs = jobs;
        this.companies = companies;
        this.objectMapper = objectMapper;
    }

    public List<UserContext> activeUsers() {
        return users.findByEnabledTrueOrderByCreatedAtAsc().stream().map(this::context).toList();
    }

    public UserContext context(AppUser user) {
        return new UserContext(user, profiles.forUser(user.getId()), settings.preferencesFor(user.getId()));
    }

    public Optional<UserContext> context(UUID userId) {
        return users.findById(userId).map(this::context);
    }

    /** Avalia uma vaga (nova ou alterada) para todos os usuários ativos e grava o histórico do que mudou. */
    @Transactional
    public List<Outcome> evaluateForAllUsers(Job job, Company company) {
        List<Outcome> outcomes = new ArrayList<>();
        for (UserContext ctx : activeUsers()) {
            UUID userId = ctx.user().getId();
            outcomes.add(evaluate(ctx, job, company,
                    states.findByUserIdAndJobId(userId, job.getId()).orElse(null),
                    applications.existsByUserIdAndJobId(userId, job.getId()),
                    matches.findByUserIdAndJobId(userId, job.getId()).orElse(null),
                    true));
        }
        return outcomes;
    }

    /**
     * Urgentes já avaliadas, visíveis e ainda não notificadas a algum usuário: reavalia só para esses
     * usuários (para ter os motivos do alerta).
     */
    @Transactional
    public List<Outcome> evaluateUrgentPending(Job job, Company company) {
        List<Outcome> outcomes = new ArrayList<>();
        for (UserJobMatch match : matches.findByJobIdAndUrgentTrueAndVisibleTrue(job.getId())) {
            UUID userId = match.getUserId();
            UserJobState state = states.findByUserIdAndJobId(userId, job.getId()).orElse(null);
            if (state != null && (state.isNotified() || state.isDiscarded())) {
                continue;
            }
            Optional<UserContext> ctx = context(userId).filter(c -> c.user().isEnabled());
            ctx.ifPresent(c -> outcomes.add(evaluate(c, job, company, state,
                    applications.existsByUserIdAndJobId(userId, job.getId()), match, false)));
        }
        return outcomes;
    }

    /** Reavalia uma vaga para um usuário (ex.: depois de favoritar, descartar ou criar candidatura). */
    @Transactional
    public Outcome evaluateForUser(UUID userId, Job job) {
        UserContext ctx = context(userId).orElseThrow();
        Company company = job.getCompanyId() == null ? null : companies.findById(job.getCompanyId()).orElse(null);
        return evaluate(ctx, job, company,
                states.findByUserIdAndJobId(userId, job.getId()).orElse(null),
                applications.existsByUserIdAndJobId(userId, job.getId()),
                matches.findByUserIdAndJobId(userId, job.getId()).orElse(null),
                true);
    }

    /**
     * Reavalia todas as vagas guardadas para um usuário (perfil ou regras mudaram). Não notifica.
     *
     * @return quantas avaliações mudaram
     */
    @Transactional
    public int recomputeUser(UUID userId) {
        profilesInvalidate(userId);
        Optional<UserContext> found = context(userId);
        if (found.isEmpty() || !found.get().user().isEnabled()) {
            return 0;
        }
        UserContext ctx = found.get();
        Map<UUID, Company> companyById = new HashMap<>();
        companies.findAll().forEach(c -> companyById.put(c.getId(), c));
        Map<UUID, UserJobState> userStates = states.findByUserId(userId).stream()
                .collect(Collectors.toMap(UserJobState::getJobId, Function.identity()));
        Map<UUID, UserJobMatch> userMatches = matches.findByUserId(userId).stream()
                .collect(Collectors.toMap(UserJobMatch::getJobId, Function.identity()));
        Set<UUID> applied = new HashSet<>();
        applications.findByUserIdAndJobIdNotNull(userId).forEach(a -> applied.add(a.getJobId()));

        int changed = 0, visible = 0;
        for (Job job : jobs.findAll()) {
            Outcome outcome = evaluate(ctx, job, companyById.get(job.getCompanyId()), userStates.get(job.getId()),
                    applied.contains(job.getId()), userMatches.get(job.getId()), false);
            if (outcome.changed()) changed++;
            if (outcome.visible()) visible++;
        }
        log.info("Reavaliação do usuário {}: {} avaliação(ões) alterada(s), {} vaga(s) visível(is) (perfil v{}, regras v{}).",
                ctx.user().getEmail(), changed, visible, ctx.profile().version(), ctx.preferences().version());
        return changed;
    }

    /**
     * Reavalia todas as vagas para todos os usuários ativos. Transacional aqui: a chamada a
     * {@link #recomputeUser} é interna (não passa pelo proxy) e remover avaliações exige transação.
     */
    @Transactional
    public int recomputeAll() {
        int total = 0;
        for (AppUser user : users.findByEnabledTrueOrderByCreatedAtAsc()) {
            total += recomputeUser(user.getId());
        }
        return total;
    }

    private void profilesInvalidate(UUID userId) {
        settings.invalidate(userId);
        profiles.invalidate(userId);
    }

    private Outcome evaluate(UserContext ctx, Job job, Company company, UserJobState state, boolean hasApplication,
                             UserJobMatch existing, boolean recordHistory) {
        UUID userId = ctx.user().getId();
        String companyName = company == null ? null : company.getName();
        boolean pinned = (state != null && state.isFavorite()) || hasApplication;

        JobPreferenceFilter.Result hard = JobPreferenceFilter.hardRules(job, companyName, ctx.preferences());
        if (!hard.passes() && !pinned) {
            // Fora das regras do usuário e sem marcação: não materializa (remove a avaliação antiga, se houver)
            if (existing != null) {
                matches.deleteOne(userId, job.getId());
                return new Outcome(ctx, null, null, state, true);
            }
            return new Outcome(ctx, null, null, state, false);
        }

        MatchingService.MatchResult result = matching.score(job, company, ctx.profile());
        // O que o usuário ensinou com 👍/👎 (padrões repetidos, ajuste limitado e explicado)
        FeedbackLearning.Adjustment learnedAdjustment = learning.adjustmentFor(userId, job);
        result = MatchingService.adjusted(result, learnedAdjustment.points(), learnedAdjustment.notes());
        JobPreferenceFilter.Result full = JobPreferenceFilter.evaluate(job, companyName, result.score(), ctx.preferences());
        boolean visible = full.passes() || pinned;
        boolean urgent = visible && priority.matches(job, company, result.score());

        boolean created = existing == null;
        UserJobMatch match = created ? new UserJobMatch(userId, job.getId()) : existing;
        boolean changed = match.update(result.score(), result.devsecopsScore(), visible,
                visible ? null : full.reason(), urgent, ctx.profile().version(), ctx.preferences().version(),
                MatchingService.SCORING_VERSION);
        if (created || changed) {
            matches.save(match);
            if (recordHistory || changed) {
                recordHistory(userId, job, result, ctx.profile().version());
            }
        }
        return new Outcome(ctx, result, match, state, created || changed);
    }

    /** Grava no histórico quando o resultado detalhado mudou (hash do resultado + versões). */
    void recordHistory(UUID userId, Job job, MatchingService.MatchResult result, int profileVersion) {
        String breakdown;
        try {
            breakdown = objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            log.warn("Falha ao serializar avaliação da vaga {}: {}", job.getId(), e.getMessage());
            return;
        }
        String hash = HashUtil.sha256(MatchingService.SCORING_VERSION + "|" + profileVersion + "|" + breakdown);
        boolean same = history.findFirstByUserIdAndJobIdOrderByCreatedAtDesc(userId, job.getId())
                .map(m -> m.getResultHash().equals(hash))
                .orElse(false);
        if (!same) {
            history.save(new JobMatch(userId, job.getId(), profileVersion, MatchingService.SCORING_VERSION,
                    result.score(), result.devsecopsScore(), result.careerTrack(), result.opportunityType(),
                    hash, breakdown));
        }
    }
}
