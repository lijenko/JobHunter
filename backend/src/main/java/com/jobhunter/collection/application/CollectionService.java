package com.jobhunter.collection.application;

import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.CollectionRun;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.collection.infrastructure.CollectionRunRepository;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobInfoExtractor;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.application.JobRetentionProperties;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.JobPostingVersion;
import com.jobhunter.job.infrastructure.JobPostingVersionRepository;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.JobEvaluationService;
import com.jobhunter.notification.application.JobAlertService;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.shared.util.HashUtil;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Orquestra a coleta de uma fonte: coleta → normaliza → deduplica → grava a vaga GLOBAL → avalia para cada
 * usuário → alertas individuais.
 */
@Service
public class CollectionService {

    private static final Logger log = LoggerFactory.getLogger(CollectionService.class);

    private final CollectorFactory collectorFactory;
    private final JobSourceRepository sourceRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final CollectionRunRepository runRepository;
    private final JobNormalizer normalizer;
    private final JobInfoExtractor infoExtractor;
    private final JobRetentionProperties retention;
    private final JobEvaluationService evaluationService;
    private final JobPostingVersionRepository versionRepository;
    private final PersonalizationService personalization;
    private final JobAlertService alerts;
    private final com.jobhunter.ai.application.AiAlertGate aiAlertGate;
    private final com.jobhunter.salary.application.SalaryEstimator salaryEstimator;
    private final com.jobhunter.company.application.CompanyClassifier classifier;
    private final com.jobhunter.shared.http.HostRateLimiter rateLimiter;

    public CollectionService(CollectorFactory collectorFactory,
                             JobSourceRepository sourceRepository,
                             CompanyRepository companyRepository,
                             JobRepository jobRepository,
                             CollectionRunRepository runRepository,
                             JobNormalizer normalizer,
                             JobInfoExtractor infoExtractor,
                             JobRetentionProperties retention,
                             JobEvaluationService evaluationService,
                             JobPostingVersionRepository versionRepository,
                             PersonalizationService personalization,
                             JobAlertService alerts,
                             com.jobhunter.ai.application.AiAlertGate aiAlertGate,
                             com.jobhunter.salary.application.SalaryEstimator salaryEstimator,
                             com.jobhunter.company.application.CompanyClassifier classifier,
                             com.jobhunter.shared.http.HostRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
        this.classifier = classifier;
        this.aiAlertGate = aiAlertGate;
        this.salaryEstimator = salaryEstimator;
        this.collectorFactory = collectorFactory;
        this.sourceRepository = sourceRepository;
        this.companyRepository = companyRepository;
        this.jobRepository = jobRepository;
        this.runRepository = runRepository;
        this.normalizer = normalizer;
        this.infoExtractor = infoExtractor;
        this.retention = retention;
        this.evaluationService = evaluationService;
        this.versionRepository = versionRepository;
        this.personalization = personalization;
        this.alerts = alerts;
    }

    @Transactional
    public CollectionRun collectSource(JobSource source) {
        CollectionRun run = new CollectionRun(source.getId());
        Instant now = Instant.now();
        long jitter = ThreadLocalRandom.current().nextLong(0, 90);

        if (source.isCircuitOpen(now)) {
            run.finishFailure("CIRCUIT_OPEN", "Circuit breaker aberto; fonte pausada temporariamente");
            // Sem isso a fonte continuava "vencida" e gerava um registro destes a cada ciclo do agendador
            source.postpone(source.getCircuitOpenUntil(), jitter);
            sourceRepository.save(source);
            runRepository.save(run);
            return run;
        }

        // Domínio em pausa por 429 (ex.: outra busca do LinkedIn acabou de ser limitada): nem tenta
        Optional<Instant> cooldown = rateLimiter.cooldownUntil(source.getEndpointUrl());
        if (cooldown.isPresent()) {
            source.postpone(cooldown.get(), jitter);
            sourceRepository.save(source);
            run.finishFailure(CollectionResult.RATE_LIMITED, "Domínio em pausa por limite de requisições até " + cooldown.get());
            runRepository.save(run);
            log.debug("Coleta adiada (domínio em pausa por 429): {}", source.getName());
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
            Optional<Instant> pausedUntil = rateLimiter.cooldownUntil(source.getEndpointUrl());
            if (CollectionResult.RATE_LIMITED.equals(result.errorCode()) || pausedUntil.isPresent()) {
                // 429: problema de volume no domínio, não da fonte — adia sem contar falha
                source.postpone(pausedUntil.orElse(now.plusSeconds(source.getPollingIntervalSeconds())), jitter);
                log.info("Coleta adiada por limite de requisições (429): fonte={} até {}", source.getName(),
                        source.getNextRunAt());
            } else {
                source.markFailure(now, jitter);
            }
            sourceRepository.save(source);
            runRepository.save(run);
            return run;
        }

        Company sourceCompany = companyRepository.findById(source.getCompanyId()).orElse(null);
        int newJobs = 0;
        int updatedJobs = 0;

        // Ids dos anúncios presentes nesta coleta (para reconhecer republicações: veja ingest)
        java.util.Set<String> idsInThisRun = new java.util.HashSet<>();
        for (ExternalJob externalJob : result.jobs()) {
            if (externalJob.externalId() != null) {
                idsInThisRun.add(externalJob.externalId());
            }
        }

        for (ExternalJob externalJob : result.jobs()) {
            try {
                Company company = resolveCompany(externalJob, sourceCompany);
                boolean[] outcome = ingest(externalJob, source, company, idsInThisRun);
                if (outcome[0]) newJobs++;
                if (outcome[1]) updatedJobs++;
            } catch (Exception e) {
                log.warn("Falha ao processar vaga '{}': {}", externalJob.title(), e.getMessage());
            }
        }

        closeMissing(source, result.jobs(), now);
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
                .orElseGet(() -> {
                    Company created = new Company(canonical, slug, "DISCOVERED", 3, null);
                    classifier.apply(created); // empresa-alvo já nasce com prioridade, porte e segmento
                    return companyRepository.save(created);
                });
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

    /** "Empresa" que representa um site de busca (InfoJobs, oTrainee...): o anúncio não informou a empresa real. */
    private static boolean isAggregator(Company company) {
        return company != null && "AGGREGATOR".equalsIgnoreCase(company.getCategory());
    }

    /** A vaga guardada veio do mesmo tipo de fonte (mesmo site) que a coleta atual. */
    private boolean sameSourceType(JobSource source, Job job) {
        if (source.getId().equals(job.getSourceId())) {
            return true;
        }
        return sourceRepository.findById(job.getSourceId())
                .map(origin -> origin.getSourceType() == source.getSourceType())
                .orElse(false);
    }

    /**
     * @return [isNew, isUpdated]
     */
    private boolean[] ingest(ExternalJob externalJob, JobSource source, Company company,
                             java.util.Set<String> idsInThisRun) {
        String normalizedTitle = normalizer.normalizeTitle(externalJob.title());
        String normalizedLocation = normalizer.normalizeLocation(externalJob.location());
        String companySlug = company != null ? company.getSlug() : source.getCompanyId().toString();
        boolean hasExternalId = externalJob.externalId() != null;

        // Sem id externo (fontes HTML) a identidade usa o título REAL e o link: o título normalizado é uma
        // categoria ("Software Engineer") e fazia todo "Desenvolvedor ..." da mesma fonte virar uma única vaga.
        String identityHash = hasExternalId
                ? HashUtil.sha256(companySlug + "|" + normalizedTitle.toLowerCase() + "|" + normalizedLocation
                        + "|" + externalJob.externalId())
                : HashUtil.sha256(companySlug + "|" + normalizer.dedupKey(externalJob.title()) + "|" + normalizedLocation
                        + "|" + safe(externalJob.applyUrl()));
        String contentHash = HashUtil.sha256(
                safe(externalJob.title()) + "|" + safe(externalJob.description()) + "|" + safe(externalJob.location()));

        // Deduplicação, da evidência mais forte para a mais fraca:
        // 1º fonte + id externo; 2º id externo em outra busca do MESMO site (o id é do site, não da busca —
        //    título ou local editados não criam outra vaga); 3º identity hash; 4º mesmo link, para fontes sem
        //    id externo (o título de um cartão HTML pode mudar a cada dia); 5º empresa + título + cidade (a
        //    MESMA vaga vinda de fontes diferentes, ex.: Workday e LinkedIn).
        UUID companyId = company != null ? company.getId() : source.getCompanyId();
        Optional<Job> existing = Optional.empty();
        if (hasExternalId) {
            existing = jobRepository.findBySourceIdAndExternalId(source.getId(), externalJob.externalId());
            if (existing.isEmpty()) {
                boolean siteWide = source.getSourceType().hasSiteWideJobIds();
                existing = jobRepository.findByExternalIdAndSourceType(externalJob.externalId(), source.getSourceType())
                        .stream()
                        .filter(j -> siteWide || j.getCompanyId().equals(companyId))
                        .findFirst();
            }
        }
        if (existing.isEmpty()) {
            existing = jobRepository.findByIdentityHash(identityHash);
        }
        if (existing.isEmpty() && !hasExternalId && externalJob.applyUrl() != null) {
            existing = jobRepository.findByApplyUrlOrderByFirstSeenAtAsc(externalJob.applyUrl()).stream().findFirst();
        }
        if (existing.isEmpty() && !isAggregator(company)) {
            // Mesma vaga vinda de outra fonte: mesma empresa, mesmo título e mesma cidade (ou cidade não
            // informada) — sem a cidade, "Dev Júnior" em SP e no Rio virariam uma vaga só. Não vale para a
            // "empresa" de um agregador (InfoJobs, oTrainee): ali o mesmo título é de empresas diferentes.
            String titleKey = normalizer.dedupKey(externalJob.title());
            existing = jobRepository.findByCompanyId(companyId).stream()
                    .filter(j -> normalizer.dedupKey(j.getTitle()).equals(titleKey))
                    .filter(j -> normalizer.samePlace(j.getTitle(), j.getLocation(),
                            externalJob.title(), externalJob.location()))
                    .findFirst();
        }

        if (existing.isPresent()) {
            Job job = existing.get();
            job.touch();
            job.reopenIfClosed();
            // Merge entre fontes: completa dados que a outra fonte não tinha
            if (job.getPublishedAt() == null && externalJob.publishedAt() != null) {
                job.setPublishedAt(externalJob.publishedAt());
            }
            if (job.getApplyUrl() != null && job.getApplyUrl().contains("linkedin.com")
                    && externalJob.applyUrl() != null && !externalJob.applyUrl().contains("linkedin.com")) {
                job.setApplyUrl(externalJob.applyUrl()); // prefere o link direto do ATS
            }

            // Republicação: a empresa publica de novo a MESMA vaga com outro id (ex.: "… | REF#309348" depois de
            // "… | REF#308181") e depois tira a antiga do ar. Quando o anúncio guardado não veio nesta coleta e o
            // que chegou é mais novo, a vaga passa a apontar para ele, cujo link continua válido. Com os dois
            // anúncios na mesma coleta nada muda, então eles não ficam se alternando.
            if (hasExternalId && job.getExternalId() != null && !externalJob.externalId().equals(job.getExternalId())
                    && !idsInThisRun.contains(job.getExternalId())
                    && externalJob.publishedAt() != null && job.getPublishedAt() != null
                    && externalJob.publishedAt().isAfter(job.getPublishedAt())
                    && sameSourceType(source, job)) {
                job.repointTo(source.getId(), externalJob.externalId());
                job.setPublishedAt(externalJob.publishedAt());
                if (externalJob.applyUrl() != null) {
                    job.setApplyUrl(externalJob.applyUrl());
                }
                if (externalJob.sourceUrl() != null) {
                    job.setSourceUrl(externalJob.sourceUrl());
                }
            }

            // Origem do conteúdo: o MESMO anúncio — mesmo id externo vindo da própria fonte ou, sem id externo, o
            // mesmo link (várias buscas HTML listam a mesma página). Outro anúncio de título igual fundido nesta
            // vaga (ex.: duas vagas "Senior Software Engineer" no mesmo quadro) NÃO atualiza o conteúdo: os dois
            // se sobrescreviam a cada coleta, gerando versões, reavaliações e releituras da IA sem fim.
            boolean sameSource = hasExternalId
                    ? source.getId().equals(job.getSourceId()) && externalJob.externalId().equals(job.getExternalId())
                    : job.getExternalId() == null && externalJob.applyUrl() != null
                            && externalJob.applyUrl().equals(job.getApplyUrl());
            boolean hasDescription = externalJob.description() != null && !externalJob.description().isBlank();
            boolean changed = false;
            boolean reevaluate = job.getCareerTrack() == null;
            if (hasDescription && job.getDescription() == null) {
                job.setDescription(truncate(externalJob.description()));
                if (job.getLocation() == null && externalJob.location() != null) {
                    job.setLocation(externalJob.location());
                }
                if (sameSource) {
                    job.setContentHash(contentHash);
                }
                refreshDerivedFields(job, externalJob.description(), false);
                reevaluate = true;
            } else if (hasDescription && sameSource && !contentHash.equals(job.getContentHash())) {
                // A própria fonte alterou a vaga: guarda a versão anterior e atualiza o conteúdo.
                // Só a fonte de origem atualiza, para outra fonte da MESMA vaga não sobrescrever.
                versionRepository.save(JobPostingVersion.snapshotOf(job));
                job.setTitle(externalJob.title());
                job.setNormalizedTitle(normalizedTitle);
                job.setDescription(truncate(externalJob.description()));
                if (externalJob.location() != null) {
                    job.setLocation(externalJob.location());
                }
                job.setContentHash(contentHash);
                refreshDerivedFields(job, externalJob.description(), true);
                changed = true;
                reevaluate = true;
                log.info("Vaga alterada pela fonte (versão anterior guardada): {}", job.getTitle());
            } else if (!hasDescription && sameSource && job.getDescription() == null
                    && externalJob.title() != null && !externalJob.title().equals(job.getTitle())) {
                // Mesmo anúncio, sem descrição dos dois lados (fonte que só informa o título, ou descrição ainda
                // não lida): a única coisa que pode mudar é o título
                versionRepository.save(JobPostingVersion.snapshotOf(job));
                job.setTitle(externalJob.title());
                job.setNormalizedTitle(normalizedTitle);
                job.setContentHash(contentHash);
                refreshDerivedFields(job, null, true);
                changed = true;
                reevaluate = true;
                log.info("Título alterado pela fonte (versão anterior guardada): {}", job.getTitle());
            }

            // A vaga pode ter sido reconhecida pelo id externo com outro nome de empresa no anúncio
            // ("Confidencial" × "Confidential"): a avaliação usa a empresa da vaga guardada
            Company jobCompany = company != null && company.getId().equals(job.getCompanyId()) ? company
                    : companyRepository.findById(job.getCompanyId()).orElse(company);
            if (reevaluate) {
                evaluationService.analyze(job, jobCompany);
            }
            jobRepository.save(job);
            salaryEstimator.sync(job, jobCompany != null ? jobCompany.getName() : null);
            List<PersonalizationService.Outcome> outcomes = reevaluate
                    ? personalization.evaluateForAllUsers(job, jobCompany)
                    // Urgente já conhecida mas ainda não notificada a algum usuário (ex.: antes da busca prioritária)
                    : personalization.evaluateUrgentPending(job, jobCompany);
            if (!aiAlertGate.shouldDefer(job)) {
                alerts.alert(job, jobCompany, outcomes);
            }
            return new boolean[]{false, changed};
        }

        // Vaga nova: é GLOBAL — guardada se for recente e de tecnologia, independentemente das regras de
        // qualquer usuário. Cada usuário a vê (ou não) conforme o próprio perfil e as próprias configurações.
        Job job = new Job(companyId, source.getId(), externalJob.externalId(),
                externalJob.title(), externalJob.applyUrl(), identityHash, contentHash);
        job.setNormalizedTitle(normalizedTitle);
        job.setDescription(truncate(externalJob.description()));
        job.setLocation(externalJob.location());
        job.setSourceUrl(externalJob.sourceUrl());
        job.setPublishedAt(externalJob.publishedAt());
        refreshDerivedFields(job, externalJob.description(), true);
        evaluationService.analyze(job, company);

        if (retention.enabled() && !retention.isRecent(job.getPublishedAt())) {
            return new boolean[]{false, false};
        }
        if (!JobEvaluationService.isTech(job)) {
            return new boolean[]{false, false};
        }
        jobRepository.save(job);
        salaryEstimator.sync(job, company != null ? company.getName() : null);
        List<PersonalizationService.Outcome> outcomes = personalization.evaluateForAllUsers(job, company);
        // Com IA ligada, o alerta espera a leitura da vaga (nota corrigida); sem leitura no prazo, sai pelas regras
        if (!aiAlertGate.shouldDefer(job)) {
            alerts.alert(job, company, outcomes);
        }
        return new boolean[]{true, false};
    }

    /** Salário, contrato, benefícios, senioridade e modelo de trabalho a partir da descrição. */
    private void refreshDerivedFields(Job job, String description, boolean overwrite) {
        var info = infoExtractor.extract(job.getTitle(), description);
        if (overwrite || job.getSalaryInfo() == null) job.setSalaryInfo(info.salary());
        if (overwrite || job.getContractInfo() == null) job.setContractInfo(info.contract());
        if (overwrite || job.getBenefits() == null) job.setBenefits(info.benefits());
        job.setSeniority(normalizer.detectSeniority(job.getTitle(), description));
        job.setWorkMode(normalizer.detectWorkMode(job.getLocation(), description));
    }

    /** Fontes que devolvem o quadro COMPLETO da empresa: vaga ausente numa coleta bem-sucedida foi encerrada. */
    private static final java.util.Set<com.jobhunter.source.domain.SourceType> FULL_FEED_SOURCES = java.util.EnumSet.of(
            com.jobhunter.source.domain.SourceType.GREENHOUSE, com.jobhunter.source.domain.SourceType.LEVER,
            com.jobhunter.source.domain.SourceType.ASHBY);

    private int closeMissing(JobSource source, java.util.List<ExternalJob> collected, Instant now) {
        if (!FULL_FEED_SOURCES.contains(source.getSourceType())) {
            return 0;
        }
        if (collected.isEmpty()) {
            log.warn("Encerramento ignorado: {} retornou 0 vagas (feed vazio ou alterado)", source.getName());
            return 0;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        collected.forEach(j -> {
            if (j.externalId() != null) seen.add(j.externalId());
        });
        int closed = 0;
        for (Job job : jobRepository.findOpenBySource(source.getId())) {
            if (job.getExternalId() != null && !seen.contains(job.getExternalId())) {
                // Vista nesta coleta por outro anúncio de mesmo título fundido nela: o anúncio original saiu do
                // quadro, mas a vaga continua aberta (antes era reaberta e encerrada de novo a cada coleta)
                if (job.getLastSeenAt() != null && !job.getLastSeenAt().isBefore(now)) {
                    continue;
                }
                job.close(now);
                jobRepository.save(job);
                closed++;
            }
        }
        if (closed > 0) {
            log.info("Encerramento: {} vaga(s) de '{}' não estão mais no quadro da empresa", closed, source.getName());
        }
        return closed;
    }
    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String truncate(String value) {
        if (value == null) return null;
        return value.length() > 20000 ? value.substring(0, 20000) : value;
    }
}

