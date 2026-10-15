package com.jobhunter.collection.application;

import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.CollectionRun;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.collection.infrastructure.CollectionRunRepository;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.notification.application.NotificationTemplates;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.shared.util.HashUtil;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Orquestra a coleta de uma fonte: coleta -> normaliza -> deduplica -> score -> notificação.
 */
@Service
public class CollectionService {

    private static final Logger log = LoggerFactory.getLogger(CollectionService.class);

    private final CollectorFactory collectorFactory;
    private final JobSourceRepository sourceRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final CollectionRunRepository runRepository;
    private final NotificationRepository notificationRepository;
    private final JobNormalizer normalizer;
    private final com.jobhunter.job.application.JobInfoExtractor infoExtractor;
    private final MatchingService matchingService;
    private final NotificationTemplates templates;
    private final com.jobhunter.job.application.JobRetentionProperties retention;
    private final com.jobhunter.matching.application.PrioritySearchMatcher priorityMatcher;
    private final com.jobhunter.matching.application.PrioritySearchProperties prioritySearch;

    @Value("${job-hunter.matching.minimum-notification-score:65}")
    private int minimumNotificationScore;

    public CollectionService(CollectorFactory collectorFactory,
                             JobSourceRepository sourceRepository,
                             CompanyRepository companyRepository,
                             JobRepository jobRepository,
                             CollectionRunRepository runRepository,
                             NotificationRepository notificationRepository,
                             JobNormalizer normalizer,
                             com.jobhunter.job.application.JobInfoExtractor infoExtractor,
                             MatchingService matchingService,
                             NotificationTemplates templates,
                             com.jobhunter.job.application.JobRetentionProperties retention,
                             com.jobhunter.matching.application.PrioritySearchMatcher priorityMatcher,
                             com.jobhunter.matching.application.PrioritySearchProperties prioritySearch) {
        this.collectorFactory = collectorFactory;
        this.sourceRepository = sourceRepository;
        this.companyRepository = companyRepository;
        this.jobRepository = jobRepository;
        this.runRepository = runRepository;
        this.notificationRepository = notificationRepository;
        this.normalizer = normalizer;
        this.infoExtractor = infoExtractor;
        this.matchingService = matchingService;
        this.templates = templates;
        this.retention = retention;
        this.priorityMatcher = priorityMatcher;
        this.prioritySearch = prioritySearch;
    }

    @Transactional
    public CollectionRun collectSource(JobSource source) {
        CollectionRun run = new CollectionRun(source.getId());
        Instant now = Instant.now();
        long jitter = ThreadLocalRandom.current().nextLong(0, 90);

        if (source.isCircuitOpen(now)) {
            run.finishFailure("CIRCUIT_OPEN", "Circuit breaker aberto; fonte pausada temporariamente");
            runRepository.save(run);
            return run;
        }

        Optional<JobCollector> collector = collectorFactory.getCollector(source);
        if (collector.isEmpty()) {
            run.finishFailure("NO_COLLECTOR", "Nenhum coletor disponível para " + source.getSourceType());
            source.markFailure(now, jitter);
            sourceRepository.save(source);
            runRepository.save(run);
            return run;
        }

        CollectionResult result = collector.get().collect(source);
        if (!result.success()) {
            run.finishFailure(result.errorCode(), result.errorMessage());
            source.markFailure(now, jitter);
            sourceRepository.save(source);
            runRepository.save(run);
            return run;
        }

        Company sourceCompany = companyRepository.findById(source.getCompanyId()).orElse(null);
        int newJobs = 0;
        int updatedJobs = 0;

        for (ExternalJob externalJob : result.jobs()) {
            try {
                Company company = resolveCompany(externalJob, sourceCompany);
                boolean[] outcome = ingest(externalJob, source, company);
                if (outcome[0]) newJobs++;
                if (outcome[1]) updatedJobs++;
            } catch (Exception e) {
                log.warn("Falha ao processar vaga '{}': {}", externalJob.title(), e.getMessage());
            }
        }

        run.finishSuccess(result.jobs().size(), newJobs, updatedJobs);
        source.markSuccess(now, jitter);
        sourceRepository.save(source);
        runRepository.save(run);

        log.info("Coleta finalizada: fonte={} vagas={} novas={} atualizadas={}",
                source.getName(), result.jobs().size(), newJobs, updatedJobs);
        return run;
    }

    /**
     * Fontes agregadoras (Gupy, LinkedIn, Vagas.com) trazem o nome da empresa em cada anúncio.
     * Resolve (ou cria) a empresa correspondente; caso contrário usa a empresa da fonte.
     * O nome é canonicalizado (sufixos como "Brasil", "S.A.", "Digital Services" são removidos)
     * para que "Santander", "Santander Brasil" e "Santander Digital Services" sejam a MESMA
     * empresa — essencial para o dedup de notificações entre fontes.
     */
    private Company resolveCompany(ExternalJob externalJob, Company sourceCompany) {
        String companyName = externalJob.companyName();
        if (companyName == null || companyName.isBlank()) {
            return sourceCompany;
        }
        String canonical = canonicalizeCompanyName(companyName);
        String slug = slugify(canonical);
        return companyRepository.findBySlug(slug)
                .orElseGet(() -> companyRepository.save(new Company(canonical, slug, "DISCOVERED", 3, null)));
    }

    private static final java.util.regex.Pattern COMPANY_SUFFIXES = java.util.regex.Pattern.compile(
            "(?i)\\s+(brasil|brazil|s\\.?a\\.?|ltda\\.?|inc\\.?|llc|group|grupo|holding"
                    + "|digital\\s+services|technology|tecnologia|international|careers|company)\\s*$");

    /** Remove sufixos corporativos repetidamente: "Santander Digital Services" → "Santander". */
    private String canonicalizeCompanyName(String name) {
        String result = name.trim();
        String previous;
        do {
            previous = result;
            result = COMPANY_SUFFIXES.matcher(result).replaceAll("").trim();
        } while (!result.equals(previous) && !result.isBlank());
        return result.isBlank() ? name.trim() : result;
    }

    private String slugify(String value) {
        String normalized = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return normalized.isBlank() ? "empresa-desconhecida" : normalized;
    }

    /**
     * @return [isNew, isUpdated]
     */
    private boolean[] ingest(ExternalJob externalJob, JobSource source, Company company) {
        String normalizedTitle = normalizer.normalizeTitle(externalJob.title());
        String normalizedLocation = normalizer.normalizeLocation(externalJob.location());
        String companySlug = company != null ? company.getSlug() : source.getCompanyId().toString();

        String identityHash = HashUtil.sha256(companySlug + "|" + normalizedTitle.toLowerCase()
                + "|" + normalizedLocation
                + (externalJob.externalId() != null ? "|" + externalJob.externalId() : ""));
        String contentHash = HashUtil.sha256(
                safe(externalJob.title()) + "|" + safe(externalJob.description()) + "|" + safe(externalJob.location()));

        // Deduplicação: 1º por source+externalId, 2º por identity hash,
        // 3º por empresa + chave de título (pega a MESMA vaga vinda de fontes
        // diferentes, ex.: Workday e LinkedIn)
        UUID companyId = company != null ? company.getId() : source.getCompanyId();
        Optional<Job> existing = externalJob.externalId() != null
                ? jobRepository.findBySourceIdAndExternalId(source.getId(), externalJob.externalId())
                : Optional.empty();
        if (existing.isEmpty()) {
            existing = jobRepository.findByIdentityHash(identityHash);
        }
        if (existing.isEmpty()) {
            String titleKey = normalizer.dedupKey(externalJob.title());
            existing = jobRepository.findByCompanyId(companyId).stream()
                    .filter(j -> normalizer.dedupKey(j.getTitle()).equals(titleKey))
                    .findFirst();
        }

        if (existing.isPresent()) {
            Job job = existing.get();
            boolean changed = !job.getContentHash().equals(contentHash);
            job.touch();
            // Merge entre fontes: completa dados que a outra fonte não tinha
            if (job.getPublishedAt() == null && externalJob.publishedAt() != null) {
                job.setPublishedAt(externalJob.publishedAt());
            }
            if (job.getApplyUrl() != null && job.getApplyUrl().contains("linkedin.com")
                    && externalJob.applyUrl() != null && !externalJob.applyUrl().contains("linkedin.com")) {
                job.setApplyUrl(externalJob.applyUrl()); // prefere o link direto do ATS
            }
            if (job.getDescription() == null && externalJob.description() != null) {
                job.setDescription(truncate(externalJob.description()));
                var info = infoExtractor.extract(job.getTitle(), externalJob.description());
                if (job.getSalaryInfo() == null) job.setSalaryInfo(info.salary());
                if (job.getContractInfo() == null) job.setContractInfo(info.contract());
                if (job.getBenefits() == null) job.setBenefits(info.benefits());
                if (job.getLocation() == null && externalJob.location() != null) {
                    job.setLocation(externalJob.location());
                }
                // A descrição pode revelar senioridade, modelo de trabalho e sinais de tecnologia → recalcula
                job.setSeniority(normalizer.detectSeniority(job.getTitle(), externalJob.description()));
                job.setWorkMode(normalizer.detectWorkMode(job.getLocation(), externalJob.description()));
                MatchingService.MatchResult rescored = matchingService.score(job, company);
                job.setMatchScore(rescored.score());
                job.setUrgent(priorityMatcher.matches(job, company, rescored.score()));
                if (!job.isNotified() && shouldNotify(job, rescored.score())) {
                    enqueueNotification(job, company, rescored.reasons());
                }
            }
            job.setUrgent(priorityMatcher.matches(job, company, job.getMatchScore()));
            // Vaga urgente já conhecida mas nunca notificada (ex.: coletada antes da busca prioritária)
            if (job.isUrgent() && !job.isNotified()) {
                MatchingService.MatchResult current = matchingService.score(job, company);
                if (shouldNotify(job, current.score())) {
                    enqueueNotification(job, company, current.reasons());
                }
            }
            jobRepository.save(job);
            return new boolean[]{false, changed};
        }

        // Vaga nova
        Job job = new Job(companyId, source.getId(), externalJob.externalId(),
                externalJob.title(), externalJob.applyUrl(), identityHash, contentHash);
        job.setNormalizedTitle(normalizedTitle);
        job.setDescription(truncate(externalJob.description()));
        job.setLocation(externalJob.location());
        job.setSourceUrl(externalJob.sourceUrl());
        job.setPublishedAt(externalJob.publishedAt());
        job.setSeniority(normalizer.detectSeniority(externalJob.title(), externalJob.description()));
        job.setWorkMode(normalizer.detectWorkMode(externalJob.location(), externalJob.description()));

        // Extrai salário, duração de contrato e benefícios (comum em vagas trainee)
        var info = infoExtractor.extract(externalJob.title(), externalJob.description());
        job.setSalaryInfo(info.salary());
        job.setContractInfo(info.contract());
        job.setBenefits(info.benefits());

        MatchingService.MatchResult match = matchingService.score(job, company);
        job.setMatchScore(match.score());
        job.setUrgent(priorityMatcher.matches(job, company, match.score()));

        // Retenção: não grava vagas que seriam removidas pela limpeza (score baixo ou antigas)
        if (retention.enabled() && !retention.shouldKeep(match.score(), job.getPublishedAt())) {
            return new boolean[]{false, false};
        }

        if (shouldNotify(job, match.score())) {
            enqueueNotification(job, company, match.reasons());
        }
        jobRepository.save(job);
        return new boolean[]{true, false};
    }

    /** Enfileira o alerta (URGÊNCIA para a busca prioritária) e marca a vaga como notificada. */
    private void enqueueNotification(Job job, Company company, java.util.List<String> reasons) {
        String message = job.isUrgent()
                ? templates.urgentJobMessage(job, company, reasons)
                : templates.newJobMessage(job, company, reasons);
        if (job.isUrgent()) {
            log.info("🚨 URGÊNCIA: {} — {}", company != null ? company.getName() : job.getCompanyId(), job.getTitle());
        }
        notificationRepository.save(new Notification(job.getId(), message));
        job.setNotified(true);
    }

    private static final java.util.regex.Pattern NOTIFY_LOCATION = java.util.regex.Pattern.compile(
            "(?i)brasil|brazil|s[ãa]o\\s?paulo|\\bsp\\b|remoto|remote|anywhere");

    /** Janela de novidade alinhada ao filtro f_TPR das buscas (14 dias). */
    private static final Duration NOTIFY_MAX_AGE = Duration.ofDays(14);

    /**
     * Regras de notificação:
     * - score mínimo configurado (inclusive para vagas urgentes);
     * - nunca notificar estágio;
     * - somente vagas publicadas nos últimos 14 dias (30 para urgentes) quando a data é conhecida;
     * - localização: somente REMOTO ou Brasil/São Paulo (híbrido/presencial);
     * - dedup entre fontes: se a mesma vaga (empresa + título normalizado) já foi
     *   notificada via outra fonte (ex.: LinkedIn e Workday), não notifica de novo;
     * - a flag notified da vaga garante que nenhuma notificação é reenviada.
     */
    private boolean shouldNotify(Job job, int score) {
        boolean urgent = job.isUrgent();
        if (score < minimumNotificationScore) {
            return false;
        }
        if (job.getSeniority() == Seniority.INTERN) {
            return false;
        }
        Duration maxAge = urgent ? Duration.ofDays(prioritySearch.maxAgeDays()) : NOTIFY_MAX_AGE;
        Instant published = job.getPublishedAt();
        if (published != null && published.isBefore(Instant.now().minus(maxAge))) {
            return false;
        }
        // Localização: remoto sempre ok; senão precisa ser Brasil/São Paulo
        if (job.getWorkMode() != com.jobhunter.job.domain.WorkMode.REMOTE) {
            String location = job.getLocation();
            if (location == null || !NOTIFY_LOCATION.matcher(location).find()) {
                return false;
            }
        }
        if (job.getNormalizedTitle() != null && jobRepository
                .existsByCompanyIdAndNormalizedTitleIgnoreCaseAndNotifiedTrue(job.getCompanyId(), job.getNormalizedTitle())) {
            log.info("Notificação suprimida (duplicada entre fontes): {} — {}", job.getCompanyId(), job.getTitle());
            return false;
        }
        return true;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String truncate(String value) {
        if (value == null) return null;
        return value.length() > 20000 ? value.substring(0, 20000) : value;
    }
}

