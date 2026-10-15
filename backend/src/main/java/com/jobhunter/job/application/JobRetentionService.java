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

/**
 * Política de retenção de vagas.
 *
 * <p>Remove vagas globais cuja data de publicação (ou, na ausência dela, a data em que foram vistas pela
 * primeira vez) seja mais antiga que {@code job-hunter.retention.max-age-days}. Score e regras são de cada
 * usuário e só ocultam a vaga para ele — nunca a removem. Favoritas de qualquer usuário (com
 * {@code keep-favorites}) e vagas com candidatura nunca são removidas.</p>
 *
 * <p>A limpeza roda no startup (após o re-score, via {@code RetentionStartupRunner}) e depois
 * periodicamente a cada {@code worker-delay-ms}. Histórico de avaliações, versões e notificações
 * das vagas removidas são limpos junto.</p>
 */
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

    /** Quantidade de vagas que seriam removidas agora (útil para diagnóstico). */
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