package com.jobhunter.job.presentation;

import com.jobhunter.job.application.JobRetentionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Operações administrativas sobre vagas. */
@RestController
@RequestMapping("/api/v1/admin/jobs")
public class JobAdminController {

    private final JobRetentionService retentionService;

    public JobAdminController(JobRetentionService retentionService) {
        this.retentionService = retentionService;
    }

    /** Quantas vagas seriam removidas pela política de retenção (dry-run). */
    @GetMapping("/purge")
    public Map<String, Object> preview() {
        return Map.of(
                "maxAgeDays", retentionService.maxAgeDays(),
                "minScore", retentionService.minScore(),
                "lowScoreDeleted", retentionService.deletesLowScore(),
                "expiredJobs", retentionService.countExpired()
        );
    }

    /** Dispara a limpeza imediatamente. */
    @PostMapping("/purge")
    public Map<String, Object> purge() {
        int removed = retentionService.purge();
        return Map.of(
                "maxAgeDays", retentionService.maxAgeDays(),
                "minScore", retentionService.minScore(),
                "lowScoreDeleted", retentionService.deletesLowScore(),
                "removed", removed
        );
    }
}

