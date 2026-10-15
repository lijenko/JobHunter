package com.jobhunter.shared.observability;

import com.jobhunter.job.domain.JobStatus;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.domain.NotificationStatus;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.tracking.domain.ApplicationStatus;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final JobRepository jobRepository;
    private final NotificationRepository notificationRepository;
    private final JobApplicationRepository applicationRepository;

    public StatsController(JobRepository jobRepository, NotificationRepository notificationRepository,
                           JobApplicationRepository applicationRepository) {
        this.jobRepository = jobRepository;
        this.notificationRepository = notificationRepository;
        this.applicationRepository = applicationRepository;
    }

    /** {@code totalJobs} conta só as vagas visíveis (sem arquivadas por score baixo nem descartadas). */
    @GetMapping
    public Map<String, Object> stats() {
        List<ApplicationStatus> interviews = Arrays.stream(ApplicationStatus.values())
                .filter(ApplicationStatus::isInterview).toList();
        List<ApplicationStatus> active = Arrays.stream(ApplicationStatus.values())
                .filter(ApplicationStatus::isActive).toList();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalJobs", jobRepository.countByArchivedFalseAndDiscardedFalse());
        stats.put("newLast24h", jobRepository.countByArchivedFalseAndDiscardedFalseAndFirstSeenAtAfter(
                Instant.now().minus(Duration.ofHours(24))));
        stats.put("highCompatibility", jobRepository.countByArchivedFalseAndDiscardedFalseAndMatchScoreGreaterThanEqual(80));
        stats.put("openJobs", jobRepository.countByStatus(JobStatus.OPEN) + jobRepository.countByStatus(JobStatus.REPUBLISHED));
        stats.put("closedJobs", jobRepository.countByStatus(JobStatus.CLOSED));
        stats.put("archivedJobs", jobRepository.countByArchivedTrue());
        stats.put("discardedJobs", jobRepository.countByDiscardedTrue());
        stats.put("applicationsActive", applicationRepository.countByStatusIn(active));
        stats.put("applicationsSent", applicationRepository.countByAppliedAtIsNotNull());
        stats.put("interviewsInProgress", applicationRepository.countByStatusIn(interviews));
        stats.put("notificationsDelivered", notificationRepository.countByStatus(NotificationStatus.DELIVERED));
        stats.put("notificationsPending", notificationRepository.countByStatus(NotificationStatus.PENDING));
        stats.put("notificationsFailed", notificationRepository.countByStatus(NotificationStatus.FAILED));
        return stats;
    }
}