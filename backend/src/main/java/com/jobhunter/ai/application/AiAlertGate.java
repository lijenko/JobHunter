package com.jobhunter.ai.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.application.JobAlertService;
import com.jobhunter.personalization.application.PersonalizationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Com a IA ligada, o alerta de uma vaga nova espera a leitura dela (a nota já sai corrigida: área, nível,
 * suporte, afirmativas). Se a IA não ler a tempo ({@code alert-grace-minutes}) ou falhar, o alerta sai pelas
 * regras — nenhuma vaga boa fica sem aviso. Vagas antigas lidas depois (backlog) não geram alerta retroativo.
 */
@Service
public class AiAlertGate {

    private static final Logger log = LoggerFactory.getLogger(AiAlertGate.class);
    /** Só vagas descobertas há menos disso recebem alerta depois da leitura. */
    static final Duration ALERT_WINDOW = Duration.ofHours(24);

    private final AiGateway gateway;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final PersonalizationService personalization;
    private final JobAlertService alerts;
    private final Duration grace;
    /** Vagas já liberadas pelo prazo (evita reavaliar a cada rodada). */
    private final Map<UUID, Instant> released = new ConcurrentHashMap<>();

    public AiAlertGate(AiGateway gateway, JobRepository jobs, CompanyRepository companies,
                       PersonalizationService personalization, JobAlertService alerts,
                       @Value("${job-hunter.ai.alert-grace-minutes:15}") long graceMinutes) {
        this.gateway = gateway;
        this.jobs = jobs;
        this.companies = companies;
        this.personalization = personalization;
        this.alerts = alerts;
        this.grace = Duration.ofMinutes(Math.max(0, graceMinutes));
    }

    /** O alerta desta vaga deve esperar a leitura da IA? */
    public boolean shouldDefer(Job job) {
        return gateway.enabled() && gateway.properties().autoAnalyze() && job.insight() == null
                && job.getAiFailures() < 3 && !grace.isZero()
                && job.getFirstSeenAt() != null && job.getFirstSeenAt().isAfter(Instant.now().minus(grace));
    }

    /** Depois da leitura: alerta (com a nota corrigida) se a vaga for recente. */
    public void afterInsight(Job job, Company company, List<PersonalizationService.Outcome> outcomes) {
        if (job.getFirstSeenAt() != null && job.getFirstSeenAt().isAfter(Instant.now().minus(ALERT_WINDOW))) {
            alerts.alert(job, company, outcomes);
        }
    }

    /** Prazo esgotado sem leitura (fila, orçamento ou falha): alerta pelas regras. */
    @Scheduled(fixedDelayString = "${job-hunter.ai.alert-sweep-ms:60000}", initialDelayString = "${job-hunter.ai.alert-sweep-initial-ms:60000}")
    @Transactional
    public void releaseExpired() {
        if (!gateway.enabled()) {
            return;
        }
        Instant now = Instant.now();
        released.values().removeIf(at -> at.isBefore(now.minus(ALERT_WINDOW)));
        List<Job> waiting = jobs.findAwaitingAiAlert(now.minus(ALERT_WINDOW), now.minus(grace));
        int sent = 0;
        for (Job job : waiting) {
            if (released.putIfAbsent(job.getId(), now) != null) {
                continue;
            }
            Company company = job.getCompanyId() == null ? null : companies.findById(job.getCompanyId()).orElse(null);
            sent += alerts.alert(job, company, personalization.evaluateForAllUsers(job, company));
        }
        if (sent > 0) {
            log.info("IA não leu a tempo: {} alerta(s) enviados pelas regras", sent);
        }
    }
}
