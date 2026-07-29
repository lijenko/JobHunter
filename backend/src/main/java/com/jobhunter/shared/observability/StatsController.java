package com.jobhunter.shared.observability;

import com.jobhunter.job.domain.JobStatus;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.domain.NotificationStatus;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final JobRepository jobRepository;
    private final NotificationRepository notificationRepository;

    public StatsController(JobRepository jobRepository, NotificationRepository notificationRepository) {
        this.jobRepository = jobRepository;
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    public Map<String, Object> stats() {
        return Map.of(
                "totalJobs", jobRepository.count(),
                "openJobs", jobRepository.countByStatus(JobStatus.OPEN),
                "notificationsDelivered", notificationRepository.countByStatus(NotificationStatus.DELIVERED),
                "notificationsPending", notificationRepository.countByStatus(NotificationStatus.PENDING),
                "notificationsFailed", notificationRepository.countByStatus(NotificationStatus.FAILED)
        );
    }
}

