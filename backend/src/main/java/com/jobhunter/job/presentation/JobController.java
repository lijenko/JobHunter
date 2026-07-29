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
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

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
        return jobRepository.findAll(pageable).map(this::toResponse);
    }

    /** Vagas descobertas nos últimos N dias (padrão 7) — visão inicial do app. */
    @GetMapping("/recent")
    public Page<JobResponse> recent(@RequestParam(name = "days", defaultValue = "7") int days,
                                    @PageableDefault(size = 50, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        java.time.Instant after = java.time.Instant.now().minus(java.time.Duration.ofDays(Math.max(1, Math.min(days, 90))));
        return jobRepository.findByFirstSeenAtAfter(after, pageable).map(this::toResponse);
    }

    @GetMapping("/search")
    public Page<JobResponse> search(@RequestParam("q") String query,
                                    @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return jobRepository.search(query, pageable).map(this::toResponse);
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        return toResponse(findJob(id));
    }

    @PostMapping("/{id}/favorite")
    public JobResponse favorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(true);
        return toResponse(jobRepository.save(job));
    }

    @DeleteMapping("/{id}/favorite")
    public JobResponse unfavorite(@PathVariable UUID id) {
        Job job = findJob(id);
        job.setFavorite(false);
        return toResponse(jobRepository.save(job));
    }

    private Job findJob(UUID id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + id));
    }

    private JobResponse toResponse(Job job) {
        String companyName = companyRepository.findById(job.getCompanyId())
                .map(Company::getName)
                .orElse(null);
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
                job.getFirstSeenAt(),
                job.getPublishedAt()
        );
    }
}

