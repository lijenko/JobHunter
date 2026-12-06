package com.jobhunter.job.application;

import com.jobhunter.job.infrastructure.JobPostingVersionRepository;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.infrastructure.JobMatchRepository;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class JobRetentionService {
    private static final Logger log = LoggerFactory.getLogger(JobRetentionService.class);

    private final JobRepository jobRepository;
    private final NotificationRepository notificationRepository;
    private final JobMatchRepository matchRepository;
    private final JobPostingVersionRepository versionRepository;
    private final JobRetentionProperties properties;

    public JobRetentionService(JobRepository jobRepository,
                               NotificationRepository notificationRepository,
                               JobMatchRepository matchRepository,
                               JobPostingVersionRepository versionRepository,
                               JobRetentionProperties properties) {
        this.jobRepository = jobRepository;
        this.notificationRepository = notificationRepository;
        this.matchRepository = matchRepository;
        this.versionRepository = versionRepository;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${job-hunter.retention.worker-delay-ms:86400000}",
            initialDelayString = "${job-hunter.retention.worker-delay-ms:86400000}")
    public void purgeExpiredJobs() {
        if (!properties.enabled()) {
            return;
        }
        purge();
    }

    @Transactional
    public int purge() {
        Instant cutoff = cutoff();
        boolean keepFavorites = properties.keepFavorites();
        if (jobRepository.countExpired(cutoff, keepFavorites) == 0) {
            log.debug("Retenção: nenhuma vaga com mais de {} dias para remover", properties.maxAgeDays());
            return 0;
        }
        int removed = jobRepository.deleteExpired(cutoff, keepFavorites);
        int orphanNotifications = notificationRepository.deleteOrphans();
        int orphanMatches = matchRepository.deleteOrphans();
        int orphanVersions = versionRepository.deleteOrphans();
        log.info("Retenção: {} vaga(s) com mais de {} dias removida(s); limpos {} notificação(ões), {} avaliação(ões) "
                        + "e {} versão(ões) órfãs (corte: {}, favoritas {})",
                removed, properties.maxAgeDays(), orphanNotifications, orphanMatches, orphanVersions, cutoff,
                keepFavorites ? "preservadas" : "incluídas");
        return removed;
    }

    public long countExpired() {
        return jobRepository.countExpired(cutoff(), properties.keepFavorites());
    }

    public int maxAgeDays() {
        return properties.maxAgeDays();
    }

    public boolean enabled() {
        return properties.enabled();
    }

    private Instant cutoff() {
        return Instant.now().minus(Duration.ofDays(properties.maxAgeDays()));
    }
}