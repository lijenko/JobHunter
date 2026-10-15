package com.jobhunter.job.presentation;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    /** Quais vagas listar: visíveis (padrão), arquivadas por score baixo, descartadas ou todas. */
    public enum Visibility { VISIBLE, ARCHIVED, DISCARDED, ALL }

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final AuditService audit;
    private final com.jobhunter.matching.application.MatchingService matchingService;
    private final com.jobhunter.matching.infrastructure.JobMatchRepository matchRepository;
    private final com.jobhunter.job.infrastructure.JobPostingVersionRepository versionRepository;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public JobController(JobRepository jobRepository, CompanyRepository companyRepository, AuditService audit,
                         com.jobhunter.matching.application.MatchingService matchingService,
                         com.jobhunter.matching.infrastructure.JobMatchRepository matchRepository,
                         com.jobhunter.job.infrastructure.JobPostingVersionRepository versionRepository,
                         com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.audit = audit;
        this.matchingService = matchingService;
        this.matchRepository = matchRepository;
        this.versionRepository = versionRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Avaliação atual da vaga com o perfil vigente ("Por que esta vaga é recomendada?"): critérios com
     * pesos e evidências, competências atendidas/ausentes, pontos positivos, riscos e incertezas.
     */
    @GetMapping("/{id}/evaluation")
    public com.jobhunter.matching.application.MatchingService.MatchResult evaluation(@PathVariable UUID id) {
        Job job = findJob(id);
        Company company = job.getCompanyId() == null ? null : companyRepository.findById(job.getCompanyId()).orElse(null);
        return matchingService.score(job, company);
    }

    /** Histórico de avaliações: um registro por mudança de resultado (perfil, regras ou conteúdo da vaga). */
    @GetMapping("/{id}/matches")
    public java.util.List<MatchHistoryEntry> matches(@PathVariable UUID id) {
        findJob(id);
        return matchRepository.findByJobIdOrderByCreatedAtDesc(id).stream()
                .map(m -> new MatchHistoryEntry(m.getId(), m.getCreatedAt(), m.getProfileVersion(), m.getScoringVersion(),
                        m.getTotalScore(), m.getDevsecopsScore(), m.getCareerTrack(), m.getOpportunityType(),
                        parse(m.getBreakdown())))
                .toList();
    }

    /** Versões anteriores do anúncio, gravadas quando a própria fonte alterou título, descrição ou local. */
    @GetMapping("/{id}/versions")
    public java.util.List<VersionEntry> versions(@PathVariable UUID id) {
        findJob(id);
        return versionRepository.findByJobIdOrderByCapturedAtDesc(id).stream()
                .map(v -> new VersionEntry(v.getId(), v.getCapturedAt(), v.getTitle(), v.getLocation(), v.getDescription()))
                .toList();
    }

    public record MatchHistoryEntry(UUID id, Instant createdAt, int profileVersion, String scoringVersion,
                                    int totalScore, Integer devsecopsScore, String careerTrack,
                                    String opportunityType, com.fasterxml.jackson.databind.JsonNode breakdown) {
    }

    public record VersionEntry(UUID id, Instant capturedAt, String title, String location, String description) {
    }

    private com.fasterxml.jackson.databind.JsonNode parse(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    @GetMapping
    public Page<JobResponse> list(@RequestParam(name = "visibility", defaultValue = "VISIBLE") Visibility visibility,
                                  @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return toResponsePage(find(visibility, Instant.EPOCH, pageable));
    }

    /** Vagas descobertas nos últimos N dias (padrão 7) — visão inicial do app. */
    @GetMapping("/recent")
    public Page<JobResponse> recent(@RequestParam(name = "days", defaultValue = "7") int days,
                                    @RequestParam(name = "visibility", defaultValue = "VISIBLE") Visibility visibility,
                                    @PageableDefault(size = 50, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Instant after = Instant.now().minus(Duration.ofDays(Math.max(1, Math.min(days, 90))));
        return toResponsePage(find(visibility, after, pageable));
    }

    @GetMapping("/search")
    public Page<JobResponse> search(@RequestParam("q") String query,
                                    @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return toResponsePage(jobRepository.searchVisible(query, pageable));
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        Job job = findJob(id);
        return JobResponse.of(job, companyName(job.getCompanyId()));
    }

    @PostMapping("/{id}/favorite")
    @Transactional
    public JobResponse favorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(true);
        job.setArchived(false);
        return save(job);
    }

    @DeleteMapping("/{id}/favorite")
    @Transactional
    public JobResponse unfavorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(false);
        return save(job);
    }

    /** Descarta a vaga: some das listagens e não volta com reavaliações. */
    @PostMapping("/{id}/discard")
    @Transactional
    public JobResponse discard(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setDiscarded(true);
        audit.record("JOB_DISCARDED", "Job", id, job.getTitle());
        return save(job);
    }

    @DeleteMapping("/{id}/discard")
    @Transactional
    public JobResponse restore(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setDiscarded(false);
        audit.record("JOB_RESTORED", "Job", id, job.getTitle());
        return save(job);
    }

    private Page<Job> find(Visibility visibility, Instant after, Pageable pageable) {
        return switch (visibility) {
            case VISIBLE -> jobRepository.findByArchivedFalseAndDiscardedFalseAndFirstSeenAtAfter(after, pageable);
            case ARCHIVED -> jobRepository.findByArchivedTrueAndDiscardedFalseAndFirstSeenAtAfter(after, pageable);
            case DISCARDED -> jobRepository.findByDiscardedTrueAndFirstSeenAtAfter(after, pageable);
            case ALL -> jobRepository.findByFirstSeenAtAfter(after, pageable);
        };
    }

    private JobResponse save(Job job) {
        Job saved = jobRepository.save(job);
        return JobResponse.of(saved, companyName(saved.getCompanyId()));
    }

    private Job findJob(UUID id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + id));
    }

    private String companyName(UUID companyId) {
        if (companyId == null) {
            return null;
        }
        return companyRepository.findById(companyId).map(Company::getName).orElse(null);
    }

    /** Carrega os nomes das empresas da página em uma única query (evita N+1). */
    private Page<JobResponse> toResponsePage(Page<Job> page) {
        Set<UUID> companyIds = page.getContent().stream()
                .map(Job::getCompanyId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = companyIds.isEmpty()
                ? Map.of()
                : companyRepository.findAllById(companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getName, (a, b) -> a));
        return page.map(job -> JobResponse.of(job, names.get(job.getCompanyId())));
    }
}