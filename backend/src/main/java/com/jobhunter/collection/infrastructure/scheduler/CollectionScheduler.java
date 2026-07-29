package com.jobhunter.collection.infrastructure.scheduler;

import com.jobhunter.collection.application.CollectionService;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Scheduler: busca fontes com next_run_at vencido e dispara a coleta.
 */
@Component
public class CollectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(CollectionScheduler.class);

    private final JobSourceRepository sourceRepository;
    private final CollectionService collectionService;

    public CollectionScheduler(JobSourceRepository sourceRepository, CollectionService collectionService) {
        this.sourceRepository = sourceRepository;
        this.collectionService = collectionService;
    }

    @Scheduled(fixedDelayString = "${job-hunter.scheduler.dispatcher-delay-ms:30000}", initialDelay = 10000)
    public void schedulePendingSources() {
        List<JobSource> dueSources = sourceRepository.findDueSources(Instant.now());
        if (dueSources.isEmpty()) {
            return;
        }
        log.info("Executando coleta de {} fonte(s)", dueSources.size());
        for (JobSource source : dueSources) {
            try {
                collectionService.collectSource(source);
            } catch (Exception e) {
                log.error("Erro inesperado na coleta da fonte {}: {}", source.getName(), e.getMessage(), e);
            }
        }
    }
}

