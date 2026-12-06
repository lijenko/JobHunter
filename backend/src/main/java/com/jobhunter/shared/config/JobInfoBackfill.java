package com.jobhunter.shared.config;

import com.jobhunter.job.application.JobInfoExtractor;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Backfill único: enriquece vagas antigas (sem salário/benefícios extraídos)
 * com as informações da descrição. Vagas novas já são enriquecidas na coleta.
 */
@Configuration
public class JobInfoBackfill {

    private static final Logger log = LoggerFactory.getLogger(JobInfoBackfill.class);

    @Bean
    @Order(2)
    CommandLineRunner backfillJobInfo(JobRepository jobRepository, JobInfoExtractor extractor) {
        return args -> {
            var jobs = jobRepository.findAll().stream()
                    .filter(j -> j.getSalaryInfo() == null && j.getBenefits() == null && j.getContractInfo() == null)
                    .filter(j -> j.getDescription() != null && !j.getDescription().isBlank())
                    .toList();
            int enriched = 0;
            for (Job job : jobs) {
                var info = extractor.extract(job.getTitle(), job.getDescription());
                if (info.salary() != null || info.contract() != null || info.benefits() != null) {
                    job.setSalaryInfo(info.salary());
                    job.setContractInfo(info.contract());
                    job.setBenefits(info.benefits());
                    jobRepository.save(job);
                    enriched++;
                }
            }
            if (enriched > 0) {
                log.info("Backfill: {} vagas enriquecidas com salário/contrato/benefícios.", enriched);
            }
        };
    }
}

