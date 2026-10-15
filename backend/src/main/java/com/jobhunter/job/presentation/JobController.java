package com.jobhunter.job.presentation;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;

    public JobController(JobRepository jobRepository, CompanyRepository companyRepository) {
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
    }

    @GetMapping
    public Page<JobResponse> list(@PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return toResponsePage(jobRepository.findAll(pageable));
    }

    /** Vagas descobertas nos últimos N dias (padrão 7) — visão inicial do app. */
    @GetMapping("/recent")
    public Page<JobResponse> recent(@RequestParam(name = "days", defaultValue = "7") int days,
                                    @PageableDefault(size = 50, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        java.time.Instant after = java.time.Instant.now().minus(java.time.Duration.ofDays(Math.max(1, Math.min(days, 90))));
        return toResponsePage(jobRepository.findByFirstSeenAtAfter(after, pageable));
    }

    @GetMapping("/search")
    public Page<JobResponse> search(@RequestParam("q") String query,
                                    @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return toResponsePage(jobRepository.search(query, pageable));
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        Job job = findJob(id);
        return toResponse(job, companyName(job.getCompanyId()));
    }

    @PostMapping("/{id}/favorite")
    @Transactional
    public JobResponse favorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(true);
        Job saved = jobRepository.save(job);
        return toResponse(saved, companyName(saved.getCompanyId()));
    }

    @DeleteMapping("/{id}/favorite")
    @Transactional
    public JobResponse unfavorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(false);
        Job saved = jobRepository.save(job);
        return toResponse(saved, companyName(saved.getCompanyId()));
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
        return page.map(job -> toResponse(job, names.get(job.getCompanyId())));
    }

    private JobResponse toResponse(Job job, String companyName) {
        return new JobResponse(
                job.getId(),
                companyName,
                job.getTitle(),
                job.getSeniority() != null ? job.getSeniority().name() : null,
                job.getLocation(),
                job.getWorkMode() != null ? job.getWorkMode().name() : null,
                job.getMatchScore(),
                job.getSalaryInfo(),
                job.getContractInfo(),
                job.getBenefits(),
                job.getApplyUrl(),
                job.getStatus().name(),
                job.isFavorite(),
                job.isUrgent(),
                job.getFirstSeenAt(),
                job.getPublishedAt()
        );
    }
}

