package com.jobhunter.job.application;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Detecta vagas provavelmente encerradas em fontes de busca (LinkedIn, Workday, Vagas.com...), que não
 * devolvem o quadro completo da empresa: vaga não vista há {@code job-hunter.closure.stale-after-days}
 * dias é marcada como encerrada. Se voltar a aparecer, é reaberta como REPUBLISHED.
 * Fontes com feed completo (Greenhouse, Lever) são encerradas na própria coleta.
 */
@Service
public class JobClosureService {

    private static final Logger log = LoggerFactory.getLogger(JobClosureService.class);

    private final JobRepository jobRepository;
    private final int staleAfterDays;

    public JobClosureService(JobRepository jobRepository,
                             @Value("${job-hunter.closure.stale-after-days:21}") int staleAfterDays) {
        this.jobRepository = jobRepository;
        this.staleAfterDays = Math.max(1, staleAfterDays);
    }

    @Scheduled(fixedDelayString = "${job-hunter.closure.worker-delay-ms:21600000}", initialDelay = 300000)
    public void closeStaleJobsPeriodically() {
        closeStaleJobs(Instant.now());
    }

    @Transactional
    public int closeStaleJobs(Instant now) {
        Instant before = now.minus(Duration.ofDays(staleAfterDays));
        List<Job> stale = jobRepository.findOpenNotSeenSince(before);
        for (Job job : stale) {
            job.close(now);
        }
        jobRepository.saveAll(stale);
        if (!stale.isEmpty()) {
            log.info("Encerramento: {} vaga(s) não vistas há mais de {} dias marcadas como encerradas",
                    stale.size(), staleAfterDays);
        }
        return stale.size();
    }
}
