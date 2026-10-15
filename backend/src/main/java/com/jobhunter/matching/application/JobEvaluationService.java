package com.jobhunter.matching.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.preferences.application.JobPreferenceFilter;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.domain.JobMatch;
import com.jobhunter.matching.infrastructure.JobMatchRepository;
import com.jobhunter.profile.application.CandidateProfileService;
import com.jobhunter.profile.application.ProfileChangedEvent;
import com.jobhunter.salary.application.SalaryParser;
import com.jobhunter.shared.util.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Aplica o resultado do matching às vagas: score, alinhamento DevSecOps, trilha, tipo de
 * oportunidade, flag de urgência e arquivamento (score abaixo do mínimo). Registra o histórico
 * de avaliações ({@link JobMatch}) sempre que o resultado muda. Reavalia todas as vagas quando
 * o perfil muda — inclusive as arquivadas, que podem voltar a aparecer.
 */
@Service
public class JobEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(JobEvaluationService.class);

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final JobMatchRepository matchRepository;
    private final MatchingService matchingService;
    private final PrioritySearchMatcher priorityMatcher;
    private final com.jobhunter.preferences.application.UserSettingsService settings;
    private final CandidateProfileService profileService;
    private final com.jobhunter.tracking.infrastructure.JobApplicationRepository applications;
    private final com.jobhunter.job.application.JobNormalizer normalizer;
    private final ObjectMapper objectMapper;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean pending = new AtomicBoolean(false);

    public JobEvaluationService(JobRepository jobRepository, CompanyRepository companyRepository,
                                JobMatchRepository matchRepository, MatchingService matchingService,
                                PrioritySearchMatcher priorityMatcher,
                                com.jobhunter.preferences.application.UserSettingsService settings,
                                CandidateProfileService profileService,
                                com.jobhunter.tracking.infrastructure.JobApplicationRepository applications,
                                com.jobhunter.job.application.JobNormalizer normalizer,
                                ObjectMapper objectMapper) {
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.matchRepository = matchRepository;
        this.matchingService = matchingService;
        this.priorityMatcher = priorityMatcher;
        this.settings = settings;
        this.profileService = profileService;
        this.applications = applications;
        this.normalizer = normalizer;
        this.objectMapper = objectMapper;
    }

    /**
     * Calcula e aplica o score à vaga (sem salvar a vaga). Se a vaga já está persistida,
     * grava um novo {@link JobMatch} quando o resultado mudou.
     */
    public MatchingService.MatchResult evaluate(Job job, Company company, MatchProfile profile, boolean persisted) {
        boolean hasApplication = persisted && applications.findFirstByJobId(job.getId()).isPresent();
        return evaluate(job, company, profile, persisted, hasApplication);
    }

    private MatchingService.MatchResult evaluate(Job job, Company company, MatchProfile profile, boolean persisted,
                                                 boolean hasApplication) {
        applySalary(job);
        MatchingService.MatchResult result = matchingService.score(job, company, profile);
        job.setMatchScore(result.score());
        job.setDevsecopsScore(result.devsecopsScore());
        job.setCareerTrack(result.careerTrack());
        job.setOpportunityType(result.opportunityType());
        // Regras do usuário (score mínimo, nível, local, áreas, afirmativas...): fora delas a vaga fica
        // oculta com o motivo registrado, e volta se as regras mudarem. Favoritas e com candidatura ficam visíveis.
        JobPreferenceFilter.Result filter = JobPreferenceFilter.evaluate(job, company == null ? null : company.getName(),
                settings.ownerPreferences());
        boolean hidden = !filter.passes() && !job.isFavorite() && !hasApplication;
        job.setArchived(hidden);
        job.setHiddenReason(hidden ? filter.reason() : null);
        job.setUrgent(!hidden && priorityMatcher.matches(job, company, result.score()));
        if (persisted) {
            recordMatch(job, result, profile.version());
        }
        return result;
    }

    public MatchingService.MatchResult evaluate(Job job, Company company) {
        return evaluate(job, company, profileService.current(), false);
    }

    /** Grava o histórico de match de uma vaga recém-persistida. */
    public void recordMatch(Job job, MatchingService.MatchResult result, int profileVersion) {
        String breakdown;
        try {
            breakdown = objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            log.warn("Falha ao serializar match da vaga {}: {}", job.getId(), e.getMessage());
            return;
        }
        String hash = HashUtil.sha256(MatchingService.SCORING_VERSION + "|" + profileVersion + "|" + breakdown);
        boolean same = matchRepository.findFirstByJobIdOrderByCreatedAtDesc(job.getId())
                .map(m -> m.getResultHash().equals(hash))
                .orElse(false);
        if (!same) {
            matchRepository.save(new JobMatch(job.getId(), profileVersion, MatchingService.SCORING_VERSION,
                    result.score(), result.devsecopsScore(), result.careerTrack(), result.opportunityType(),
                    hash, breakdown));
        }
    }

    /** Salário mensal e tipo de contrato interpretados a partir do texto já extraído. */
    public static void applySalary(Job job) {
        String text = (job.getTitle() == null ? "" : job.getTitle()) + "\n"
                + (job.getDescription() == null ? "" : job.getDescription())
                + "\n" + (job.getContractInfo() == null ? "" : job.getContractInfo());
        SalaryParser.ParsedSalary parsed = SalaryParser.parse(job.getSalaryInfo(), text);
        job.setSalaryMin(parsed.min());
        job.setSalaryMax(parsed.max());
        job.setContractType(parsed.contractType() == SalaryParser.ContractType.UNKNOWN ? null
                : parsed.contractType().name());
    }

    /** Reavalia todas as vagas. Não gera notificações retroativas. */
    @Transactional
    public int reevaluateAll(String reason) {
        pending.set(true);
        int total = 0;
        while (pending.get() && running.compareAndSet(false, true)) {
            try {
                while (pending.getAndSet(false)) {
                    total += reevaluateOnce(reason);
                }
            } finally {
                running.set(false);
            }
        }
        if (running.get()) {
            log.info("Reavaliação já em andamento; o pedido '{}' será aplicado em seguida.", reason);
        }
        return total;
    }

    private int reevaluateOnce(String reason) {
        profileService.invalidate();
        settings.invalidate();
        MatchProfile profile = profileService.current();
        Map<UUID, Company> companies = new HashMap<>();
        companyRepository.findAll().forEach(c -> companies.put(c.getId(), c));
        java.util.Set<UUID> appliedJobs = new java.util.HashSet<>();
        applications.findAll().forEach(a -> {
            if (a.getJobId() != null) appliedJobs.add(a.getJobId());
        });

        int changed = 0;
        int archived = 0;
        for (Job job : jobRepository.findAll()) {
            Integer before = job.getMatchScore();
            Integer devBefore = job.getDevsecopsScore();
            boolean urgentBefore = job.isUrgent();
            boolean archivedBefore = job.isArchived();
            String trackBefore = job.getCareerTrack();
            Integer salaryBefore = job.getSalaryMin();
            var seniorityBefore = job.getSeniority();
            String hiddenBefore = job.getHiddenReason();
            // Regras de senioridade evoluem (ex.: Jovem Aprendiz = estágio): reaplica às vagas existentes
            job.setSeniority(normalizer.detectSeniority(job.getTitle(), job.getDescription()));

            evaluate(job, companies.get(job.getCompanyId()), profile, true, appliedJobs.contains(job.getId()));
            if (job.isArchived()) archived++;
            if (!Objects.equals(before, job.getMatchScore()) || !Objects.equals(devBefore, job.getDevsecopsScore())
                    || urgentBefore != job.isUrgent() || archivedBefore != job.isArchived()
                    || !Objects.equals(trackBefore, job.getCareerTrack())
                    || !Objects.equals(salaryBefore, job.getSalaryMin())
                    || seniorityBefore != job.getSeniority()
                    || !Objects.equals(hiddenBefore, job.getHiddenReason())) {
                jobRepository.save(job);
                changed++;
            }
        }
        log.info("Reavaliação ({}): {} vagas atualizadas, {} ocultas por score baixo ou pelas configurações (perfil v{}).",
                reason, changed, archived, profile.version());
        return changed;
    }

    public boolean isRunning() {
        return running.get();
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSettingsChanged(com.jobhunter.preferences.application.SettingsChangedEvent event) {
        if (event.affectsEvaluation()) {
            reevaluateAll("configurações v" + event.version());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onProfileChanged(ProfileChangedEvent event) {
        reevaluateAll("perfil v" + event.version() + " — " + event.reason());
    }
}
