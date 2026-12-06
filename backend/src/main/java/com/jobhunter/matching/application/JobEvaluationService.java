package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.preferences.application.SettingsChangedEvent;
import com.jobhunter.profile.application.ProfileChangedEvent;
import com.jobhunter.salary.application.SalaryParser;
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
 * Avaliação das vagas em duas partes:
 * <ul>
 *   <li><b>Global</b> ({@link #analyze}): atributos da vaga iguais para todos — salário interpretado, trilha
 *       profissional e engenharia × operacional. Gravados em {@code jobs}.</li>
 *   <li><b>Por usuário</b>: score, visibilidade, motivo e urgência — {@link PersonalizationService}.</li>
 * </ul>
 * Mudanças de perfil ou de configurações reavaliam só o usuário afetado; o startup reaplica tudo.
 */
@Service
public class JobEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(JobEvaluationService.class);

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final MatchingService matchingService;
    private final MatchProfile neutralProfile;
    private final JobNormalizer normalizer;
    private final PersonalizationService personalization;
    private final com.jobhunter.salary.application.SalaryEstimator salaryEstimator;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean pending = new AtomicBoolean(false);

    public JobEvaluationService(JobRepository jobRepository, CompanyRepository companyRepository,
                                MatchingService matchingService, MatchProfileProperties defaults,
                                JobNormalizer normalizer, PersonalizationService personalization,
                                com.jobhunter.salary.application.SalaryEstimator salaryEstimator) {
        this.salaryEstimator = salaryEstimator;
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.matchingService = matchingService;
        // Trilha e tipo de oportunidade não dependem das skills: perfil neutro só com as listas globais de termos
        this.neutralProfile = new MatchProfile(0, java.util.List.of(), java.util.List.of(), java.util.List.of(),
                defaults.negativeKeywords(), defaults.nonTechKeywords(), null, false, null);
        this.normalizer = normalizer;
        this.personalization = personalization;
    }

    /** Atributos globais da vaga (não salva): salário, nível, trilha e engenharia × operacional. */
    public void analyze(Job job, Company company) {
        applySalary(job);
        com.jobhunter.ai.domain.JobInsight ai = job.insight();
        if (ai != null) {
            // Os filtros de cada usuário usam o nível da vaga: aplica o nível lido pela IA (ex.: "Specialist I" = pleno)
            job.setSeniority(ai.effectiveSeniority(job.getSeniority()));
        }
        MatchingService.MatchResult result = matchingService.score(job, company, neutralProfile);
        job.setCareerTrack(result.careerTrack());
        job.setOpportunityType(result.opportunityType());
    }

    /** Vaga de tecnologia (as fora de tecnologia não são guardadas). */
    public static boolean isTech(Job job) {
        return !CareerTrack.NON_TECH.name().equals(job.getCareerTrack());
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

    /**
     * Reaplica as regras globais (senioridade, salário, trilha) a todas as vagas e reavalia todos os usuários.
     * Não gera notificações retroativas. Pedidos simultâneos são enfileirados.
     */
    public int reevaluateAll(String reason) {
        pending.set(true);
        int total = 0;
        while (pending.get() && running.compareAndSet(false, true)) {
            try {
                while (pending.getAndSet(false)) {
                    total += reanalyzeGlobal(reason);
                    total += personalization.recomputeAll();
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

    private int reanalyzeGlobal(String reason) {
        Map<UUID, Company> companies = new HashMap<>();
        companyRepository.findAll().forEach(c -> companies.put(c.getId(), c));
        int changed = 0;
        for (Job job : jobRepository.findAll()) {
            var seniorityBefore = job.getSeniority();
            String trackBefore = job.getCareerTrack();
            String typeBefore = job.getOpportunityType();
            Integer salaryBefore = job.getSalaryMin();
            // Regras de senioridade evoluem (ex.: Jovem Aprendiz = estágio): reaplica às vagas existentes
            job.setSeniority(normalizer.detectSeniority(job.getTitle(), job.getDescription()));
            analyze(job, companies.get(job.getCompanyId()));
            if (seniorityBefore != job.getSeniority() || !Objects.equals(trackBefore, job.getCareerTrack())
                    || !Objects.equals(typeBefore, job.getOpportunityType())
                    || !Objects.equals(salaryBefore, job.getSalaryMin())) {
                jobRepository.save(job);
                changed++;
            }
            if (job.getSalaryMin() != null || salaryBefore != null) {
                Company company = companies.get(job.getCompanyId());
                salaryEstimator.sync(job, company != null ? company.getName() : null);
            }
        }
        log.info("Reavaliação global ({}): {} vaga(s) com atributos atualizados.", reason, changed);
        return changed;
    }

    public boolean isRunning() {
        return running.get();
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onProfileChanged(ProfileChangedEvent event) {
        if (event.userId() != null) {
            personalization.recomputeUser(event.userId());
        } else {
            personalization.recomputeAll();
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSettingsChanged(SettingsChangedEvent event) {
        personalization.recomputeUser(event.userId());
    }
}