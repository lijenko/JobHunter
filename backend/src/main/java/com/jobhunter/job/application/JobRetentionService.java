package com.jobhunter.job.application;

import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Política de retenção de vagas.
 *
 * <p>Mantém apenas vagas relevantes: remove as que têm score abaixo de
 * {@code job-hunter.retention.min-score} (ou sem score) e as cuja data de publicação
 * (ou, na ausência dela, a data em que foram vistas pela primeira vez) seja mais antiga que
 * {@code job-hunter.retention.max-age-days}. Vagas favoritadas são preservadas por padrão.</p>
 *
 * <p>A limpeza roda no startup (após o re-score, via {@code RetentionStartupRunner}) e depois
 * periodicamente a cada {@code worker-delay-ms}.</p>
 */
@Service
public class JobRetentionService {

    private static final Logger log = LoggerFactory.getLogger(JobRetentionService.class);

    private final JobRepository jobRepository;
    private final NotificationRepository notificationRepository;
    private final JobRetentionProperties properties;

    public JobRetentionService(JobRepository jobRepository,
                               NotificationRepository notificationRepository,
                               JobRetentionProperties properties) {
        this.jobRepository = jobRepository;
        this.notificationRepository = notificationRepository;
        this.properties = properties;
    }

    /** Executa periodicamente; a primeira execução acontece no startup via RetentionStartupRunner. */
    @Scheduled(fixedDelayString = "${job-hunter.retention.worker-delay-ms:86400000}",
            initialDelayString = "${job-hunter.retention.worker-delay-ms:86400000}")
    public void purgeExpiredJobs() {
        if (!properties.enabled()) {
            return;
        }
        purge();
    }

    /**
     * Executa a limpeza imediatamente.
     *
     * @return quantidade de vagas removidas
     */
    @Transactional
    public int purge() {
        Instant cutoff = cutoff();
        int minScore = properties.minScore();
        boolean keepFavorites = properties.keepFavorites();

        long expected = jobRepository.countExpired(cutoff, minScore, keepFavorites);
        if (expected == 0) {
            log.debug("Retenção: nenhuma vaga com mais de {} dias ou score < {} para remover",
                    properties.maxAgeDays(), minScore);
            return 0;
        }

        int removed = jobRepository.deleteExpired(cutoff, minScore, keepFavorites);
        int orphanNotifications = notificationRepository.deleteOrphans();
        log.info("Retenção: {} vaga(s) removida(s) (mais de {} dias ou score < {}) e {} notificação(ões) "
                        + "órfã(s) limpa(s) (corte: {}, favoritas {})",
                removed, properties.maxAgeDays(), minScore, orphanNotifications, cutoff,
                keepFavorites ? "preservadas" : "incluídas");
        return removed;
    }

    /** Quantidade de vagas que seriam removidas agora (útil para diagnóstico). */
    public long countExpired() {
        return jobRepository.countExpired(cutoff(), properties.minScore(), properties.keepFavorites());
    }

    public int maxAgeDays() {
        return properties.maxAgeDays();
    }

    public int minScore() {
        return properties.minScore();
    }

    public boolean enabled() {
        return properties.enabled();
    }

    private Instant cutoff() {
        return Instant.now().minus(Duration.ofDays(properties.maxAgeDays()));
    }
}

