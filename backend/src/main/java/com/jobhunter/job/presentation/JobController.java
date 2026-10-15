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

    public JobController(JobRepository jobRepository, CompanyRepository companyRepository, AuditService audit) {
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.audit = audit;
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