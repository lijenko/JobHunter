package com.jobhunter.salary.application;

import com.jobhunter.job.domain.Job;
import com.jobhunter.salary.domain.SalaryObservation;
import com.jobhunter.salary.infrastructure.SalaryObservationRepository;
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
 * Guarda as amostras de salário divulgado e estima o salário das vagas que não divulgam
 * ({@link SalaryEstimation}). As amostras ficam em memória por alguns minutos (estimar é barato e frequente:
 * alertas, listas, detalhe).
 */
@Service
public class SalaryEstimator {

    private static final Logger log = LoggerFactory.getLogger(SalaryEstimator.class);
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final SalaryObservationRepository observations;
    private final int minSamples;
    private final Duration lookback;
    private volatile List<SalaryEstimation.Sample> cached;
    private volatile Instant cachedAt = Instant.EPOCH;

    public SalaryEstimator(SalaryObservationRepository observations,
                           @Value("${job-hunter.salary.min-samples:3}") int minSamples,
                           @Value("${job-hunter.salary.lookback-days:180}") int lookbackDays) {
        this.observations = observations;
        this.minSamples = Math.max(2, minSamples);
        this.lookback = Duration.ofDays(Math.max(30, lookbackDays));
    }

    /** Mantém a amostra da vaga em dia: grava/atualiza se ela divulga salário, remove se deixou de divulgar. */
    @Transactional
    public void sync(Job job, String companyName) {
        if (job.getSalaryMin() != null) {
            int min = job.getSalaryMin();
            int max = job.getSalaryMax() != null ? job.getSalaryMax() : min;
            SalaryObservation obs = observations.findById(job.getId())
                    .orElseGet(() -> new SalaryObservation(job.getId(),
                            job.getFirstSeenAt() != null ? job.getFirstSeenAt() : Instant.now()));
            obs.update(companyName, job.getTitle(), job.getCareerTrack(),
                    job.getSeniority() != null ? job.getSeniority().name() : null, job.getContractType(),
                    job.getLocation(), Math.min(min, max), Math.max(min, max), job.getApplyUrl());
            observations.save(obs);
            cached = null;
        } else if (observations.existsById(job.getId())) {
            observations.deleteById(job.getId());
            cached = null;
        }
    }

    /** Salário divulgado, estimativa por vagas comparáveis ou "indisponível" com o motivo. */
    public SalaryEstimation.Estimate estimate(Job job) {
        if (job.getSalaryMin() != null) {
            int max = job.getSalaryMax() != null ? job.getSalaryMax() : job.getSalaryMin();
            return SalaryEstimation.Estimate.disclosed(job.getSalaryMin(), max);
        }
        return SalaryEstimation.estimate(job.getSeniority() != null ? job.getSeniority().name() : null,
                job.getCareerTrack(), job.getContractType(), samples(), minSamples);
    }

    private List<SalaryEstimation.Sample> samples() {
        List<SalaryEstimation.Sample> current = cached;
        if (current != null && cachedAt.isAfter(Instant.now().minus(CACHE_TTL))) {
            return current;
        }
        current = observations.findByObservedAtAfter(Instant.now().minus(lookback)).stream()
                .map(o -> new SalaryEstimation.Sample(o.getTitle(), o.getCompanyName(), o.getCareerTrack(),
                        o.getSeniority(), o.getContractType(), o.getLocation(), o.getAmountMin(), o.getAmountMax(),
                        o.getUrl(), o.getObservedAt()))
                .toList();
        cached = current;
        cachedAt = Instant.now();
        return current;
    }

    /** Amostras mais antigas que a janela não servem mais para estimar. */
    @Scheduled(cron = "0 30 4 * * *", zone = "America/Sao_Paulo")
    @Transactional
    public void purgeOld() {
        int removed = observations.deleteOlderThan(Instant.now().minus(lookback));
        if (removed > 0) {
            log.info("Salário: {} amostra(s) com mais de {} dias removida(s)", removed, lookback.toDays());
            cached = null;
        }
    }
}
