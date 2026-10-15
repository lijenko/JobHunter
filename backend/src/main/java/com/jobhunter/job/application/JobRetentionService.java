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
 * <p>Remove vagas cuja data de publicação (ou, na ausência dela, a data em que foram vistas pela
 * primeira vez) seja mais antiga que {@code job-hunter.retention.max-age-days}. Vagas com score
 * abaixo de {@code min-score} são <b>arquivadas</b> pela avaliação quando
 * {@code archive-low-score: true} (ficam ocultas e voltam se o perfil mudar); só quando
 * {@code archive-low-score: false} elas também são removidas aqui. Favoritas (com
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
        int minScore = properties.minScore();
        boolean includeLowScore = deletesLowScore();
        boolean keepFavorites = properties.keepFavorites();

        long expected = jobRepository.countExpired(cutoff, minScore, includeLowScore, keepFavorites);
        if (expected == 0) {
            log.debug("Retenção: nenhuma vaga para remover ({})", criteria());
            return 0;
        }

        int removed = jobRepository.deleteExpired(cutoff, minScore, includeLowScore, keepFavorites);
        int orphanNotifications = notificationRepository.deleteOrphans();
        int orphanMatches = matchRepository.deleteOrphans();
        int orphanVersions = versionRepository.deleteOrphans();
        log.info("Retenção: {} vaga(s) removida(s) ({}); limpos {} notificação(ões), {} avaliação(ões) e {} versão(ões) "
                        + "órfãs (corte: {}, favoritas {})",
                removed, criteria(), orphanNotifications, orphanMatches, orphanVersions, cutoff,
                keepFavorites ? "preservadas" : "incluídas");
        return removed;
    }

    /** Quantidade de vagas que seriam removidas agora (útil para diagnóstico). */
    public long countExpired() {
        return jobRepository.countExpired(cutoff(), properties.minScore(), deletesLowScore(),
                properties.keepFavorites());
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

    /** Com arquivamento ligado, score baixo arquiva (não remove). */
    public boolean deletesLowScore() {
        return !properties.archiveLowScore();
    }

    private String criteria() {
        return deletesLowScore()
                ? "mais de " + properties.maxAgeDays() + " dias ou score < " + properties.minScore()
                : "mais de " + properties.maxAgeDays() + " dias; score baixo é arquivado, não removido";
    }

    private Instant cutoff() {
        return Instant.now().minus(Duration.ofDays(properties.maxAgeDays()));
    }
}