package com.jobhunter.collection.infrastructure.scheduler;

import com.jobhunter.collection.application.CollectionService;
import com.jobhunter.notification.application.NotificationWorker;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Scheduler: busca fontes com next_run_at vencido e dispara a coleta.
 *
 * <p>No startup, antes do fluxo normal, executa a <b>busca prioritária</b>: todas as fontes
 * marcadas como prioritárias são coletadas primeiro (independentemente do agendamento) e os
 * alertas gerados — incluindo os de URGÊNCIA — são enviados imediatamente ao Telegram.
 * Só então o fluxo normal começa. As coletas aguardam o fim dos runners de inicialização
 * (seed, re-score e retenção).</p>
 */
@Component
public class CollectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(CollectionScheduler.class);

    private final JobSourceRepository sourceRepository;
    private final CollectionService collectionService;
    private final NotificationWorker notificationWorker;

    private final AtomicBoolean applicationReady = new AtomicBoolean(false);
    private final AtomicBoolean prioritySweepDone = new AtomicBoolean(false);

    public CollectionScheduler(JobSourceRepository sourceRepository,
                               CollectionService collectionService,
                               NotificationWorker notificationWorker) {
        this.sourceRepository = sourceRepository;
        this.collectionService = collectionService;
        this.notificationWorker = notificationWorker;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        applicationReady.set(true);
    }

    @Scheduled(fixedDelayString = "${job-hunter.scheduler.dispatcher-delay-ms:30000}", initialDelay = 5000)
    public void schedulePendingSources() {
        if (!applicationReady.get()) {
            return;
        }
        if (prioritySweepDone.compareAndSet(false, true)) {
            runPrioritySweep();
        }

        List<JobSource> dueSources = sourceRepository.findDueSources(Instant.now());
        if (dueSources.isEmpty()) {
            return;
        }
        log.info("Executando coleta de {} fonte(s)", dueSources.size());
        for (JobSource source : dueSources) {
            collect(source);
        }
    }

    /** Coleta todas as fontes prioritárias e envia os alertas na hora, antes do fluxo normal. */
    private void runPrioritySweep() {
        List<JobSource> prioritySources = sourceRepository.findActivePrioritySources();
        if (prioritySources.isEmpty()) {
            return;
        }
        log.info("🚨 Busca prioritária: coletando {} fonte(s) antes do fluxo normal", prioritySources.size());
        for (JobSource source : prioritySources) {
            collect(source);
            flushNotifications();
        }
        log.info("🚨 Busca prioritária concluída; iniciando fluxo normal");
    }

    private void collect(JobSource source) {
        try {
            collectionService.collectSource(source);
        } catch (Exception e) {
            log.error("Erro inesperado na coleta da fonte {}: {}", source.getName(), e.getMessage(), e);
        }
    }

    private void flushNotifications() {
        try {
            notificationWorker.processQueue();
        } catch (Exception e) {
            log.warn("Falha ao enviar notificações da busca prioritária: {}", e.getMessage());
        }
    }
}