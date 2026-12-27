package com.jobhunter.ai.application;

import com.jobhunter.ai.domain.JobInsight;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.JobEvaluationService;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.salary.application.SalaryEstimator;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class JobAiService {
    private static final Logger log = LoggerFactory.getLogger(JobAiService.class);

    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final JobInsightReader reader;
    private final JobEvaluationService evaluation;
    private final PersonalizationService personalization;
    private final AiGateway gateway;
    private final TransactionTemplate tx;
    private final AiAlertGate alertGate;
    private final SalaryEstimator salaryEstimator;

    public JobAiService(JobRepository jobs, CompanyRepository companies, JobInsightReader reader,
                        JobEvaluationService evaluation, PersonalizationService personalization, AiGateway gateway,
                        PlatformTransactionManager transactionManager, AiAlertGate alertGate,
                        SalaryEstimator salaryEstimator) {
        this.salaryEstimator = salaryEstimator;
        this.alertGate = alertGate;
        this.jobs = jobs;
        this.companies = companies;
        this.reader = reader;
        this.evaluation = evaluation;
        this.personalization = personalization;
        this.gateway = gateway;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public record Status(boolean enabled, String model, long analyzedJobs, long pendingJobs, AiGateway.Usage usage) {
    }

    public JobInsight analyze(UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + jobId));
        Company company = company(job);
        JobInsight insight;
        try {
            insight = reader.read(job, company);
        } catch (AiException e) {
            if (e.kind() == AiException.Kind.INVALID_OUTPUT || e.kind() == AiException.Kind.PROVIDER_ERROR) {
                tx.executeWithoutResult(s -> jobs.findById(jobId).ifPresent(j -> {
                    j.markAiFailure();
                    jobs.save(j);
                }));
            }
            throw e;
        }
        String insightJson = insight.toJson();
        tx.executeWithoutResult(s -> {
            Job fresh = jobs.findById(jobId).orElseThrow();
            if (!Objects.equals(fresh.getContentHash(), job.getContentHash())) {
                return;
            }
            fresh.applyAiInsight(insightJson);
            evaluation.analyze(fresh, company);
            jobs.save(fresh);
            salaryEstimator.sync(fresh, company != null ? company.getName() : null);
            alertGate.afterInsight(fresh, company, personalization.evaluateForAllUsers(fresh, company));
        });
        return insight;
    }

    @Scheduled(fixedDelayString = "${job-hunter.ai.worker-delay-ms:120000}",
            initialDelayString = "${job-hunter.ai.worker-initial-delay-ms:90000}")
    public void analyzePending() {
        AiProperties p = gateway.properties();
        if (!gateway.enabled() || !p.autoAnalyze() || p.autoAnalyzeMaxPerRun() == 0) {
            return;
        }
        List<UUID> ids = jobs.findAiCandidates(p.autoAnalyzeMinScore(), p.autoAnalyzeMaxPerRun());
        int done = 0;
        for (UUID id : ids) {
            try {
                analyze(id);
                done++;
            } catch (AiException e) {
                if (e.kind() == AiException.Kind.BUDGET_EXCEEDED || e.kind() == AiException.Kind.UNAVAILABLE) {
                    log.info("IA: leitura automática pausada — {}", e.getMessage());
                    break;
                }
                log.warn("IA: falha ao ler a vaga {}: {}", id, e.getMessage());
            } catch (RuntimeException e) {
                log.warn("IA: erro ao aplicar a leitura da vaga {}: {}", id, e.getMessage());
            }
        }
        if (done > 0) {
            log.info("IA: {} vaga(s) lida(s) e reavaliada(s); {} pendente(s)", done, jobs.countAiPending(p.autoAnalyzeMinScore()));
        }
    }

    public Status status() {
        AiProperties p = gateway.properties();
        return new Status(gateway.enabled(), p.model(), jobs.countAiAnalyzed(), jobs.countAiPending(p.autoAnalyzeMinScore()),
                gateway.usage());
    }

    private Company company(Job job) {
        return job.getCompanyId() == null ? null : companies.findById(job.getCompanyId()).orElse(null);
    }
}
