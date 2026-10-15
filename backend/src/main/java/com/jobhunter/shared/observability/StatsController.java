package com.jobhunter.shared.observability;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.job.domain.JobStatus;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.domain.NotificationStatus;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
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
import java.util.UUID;

/** Contadores do painel do usuário autenticado (os "globais" são das vagas compartilhadas). */
@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final JobRepository jobRepository;
    private final NotificationRepository notificationRepository;
    private final JobApplicationRepository applicationRepository;
    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;
    private final AccountService accounts;

    public StatsController(JobRepository jobRepository, NotificationRepository notificationRepository,
                           JobApplicationRepository applicationRepository, UserJobMatchRepository matches,
                           UserJobStateRepository states, AccountService accounts) {
        this.jobRepository = jobRepository;
        this.notificationRepository = notificationRepository;
        this.applicationRepository = applicationRepository;
        this.matches = matches;
        this.states = states;
        this.accounts = accounts;
    }

    /** {@code totalJobs} conta só as vagas visíveis PARA O USUÁRIO (sem ocultas pelas regras dele nem descartadas). */
    @GetMapping
    public Map<String, Object> stats() {
        UUID userId = accounts.current().getId();
        List<ApplicationStatus> interviews = Arrays.stream(ApplicationStatus.values())
                .filter(ApplicationStatus::isInterview).toList();
        List<ApplicationStatus> active = Arrays.stream(ApplicationStatus.values())
                .filter(ApplicationStatus::isActive).toList();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalJobs", matches.countVisible(userId, Instant.EPOCH));
        stats.put("newLast24h", matches.countVisible(userId, Instant.now().minus(Duration.ofHours(24))));
        stats.put("highCompatibility", matches.countVisibleWithScoreAtLeast(userId, 80));
        stats.put("archivedJobs", matches.countByUserIdAndVisibleFalse(userId));
        stats.put("discardedJobs", states.countByUserIdAndDiscardedTrue(userId));
        stats.put("storedJobs", jobRepository.count());
        stats.put("openJobs", jobRepository.countByStatus(JobStatus.OPEN) + jobRepository.countByStatus(JobStatus.REPUBLISHED));
        stats.put("closedJobs", jobRepository.countByStatus(JobStatus.CLOSED));
        stats.put("applicationsActive", applicationRepository.countByUserIdAndStatusIn(userId, active));
        stats.put("applicationsSent", applicationRepository.countByUserIdAndAppliedAtIsNotNull(userId));
        stats.put("interviewsInProgress", applicationRepository.countByUserIdAndStatusIn(userId, interviews));
        stats.put("notificationsDelivered", notificationRepository.countByUserIdAndStatus(userId, NotificationStatus.DELIVERED));
        stats.put("notificationsPending", notificationRepository.countByUserIdAndStatus(userId, NotificationStatus.PENDING));
        stats.put("notificationsFailed", notificationRepository.countByUserIdAndStatus(userId, NotificationStatus.FAILED));
        return stats;
    }
}