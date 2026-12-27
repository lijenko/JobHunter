package com.jobhunter.matching.application;

import com.jobhunter.ai.domain.JobInsight;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.preferences.application.SettingsChangedEvent;
import com.jobhunter.profile.application.ProfileChangedEvent;
import com.jobhunter.salary.application.SalaryEstimator;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class JobEvaluationService {
    private static final Logger log = LoggerFactory.getLogger(JobEvaluationService.class);

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final MatchingService matchingService;
    private final MatchProfile neutralProfile;
    private final JobNormalizer normalizer;
    private final PersonalizationService personalization;
    private final SalaryEstimator salaryEstimator;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean pending = new AtomicBoolean(false);

    public JobEvaluationService(JobRepository jobRepository, CompanyRepository companyRepository,
                                MatchingService matchingService, MatchProfileProperties defaults,
                                JobNormalizer normalizer, PersonalizationService personalization,
                                SalaryEstimator salaryEstimator) {
        this.salaryEstimator = salaryEstimator;
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.matchingService = matchingService;
        this.neutralProfile = new MatchProfile(0, List.of(), List.of(), List.of(),
                defaults.negativeKeywords(), defaults.nonTechKeywords(), null, false, null);
        this.normalizer = normalizer;
        this.personalization = personalization;
    }

    public void analyze(Job job, Company company) {
        applySalary(job);
        JobInsight ai = job.insight();
        if (ai != null) {
            job.setSeniority(ai.effectiveSeniority(job.getSeniority()));
        }
        MatchingService.MatchResult result = matchingService.score(job, company, neutralProfile);
        job.setCareerTrack(result.careerTrack());
        job.setOpportunityType(result.opportunityType());
    }

    public static boolean isTech(Job job) {
        return !CareerTrack.NON_TECH.name().equals(job.getCareerTrack());
    }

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