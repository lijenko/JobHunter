package com.jobhunter.shared.config;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ajuste único das datas de publicação antigas do LinkedIn. O LinkedIn informa só o DIA da publicação e ele era
 * gravado à meia-noite UTC — 21h da véspera no Brasil —, então a vaga aparecia com a data do dia anterior no
 * cartão, no painel e nos alertas. As vagas novas já são gravadas no início do dia no Brasil
 * ({@code LinkedInCollector.parseDate}); aqui as antigas são levadas para o mesmo horário. Depois da primeira
 * execução não há mais nada a ajustar (a data corrigida não cai mais à meia-noite UTC).
 */
@Configuration
public class LinkedInPublishedDateBackfill {

    private static final Logger log = LoggerFactory.getLogger(LinkedInPublishedDateBackfill.class);
    private static final ZoneId PUBLICATION_ZONE = ZoneId.of("America/Sao_Paulo");

    @Bean
    @Order(2)
    CommandLineRunner fixLinkedInPublishedDates(JobRepository jobRepository, JobSourceRepository sourceRepository) {
        return args -> {
            Set<UUID> linkedInSources = sourceRepository.findAll().stream()
                    .filter(s -> s.getSourceType() == SourceType.LINKEDIN)
                    .map(JobSource::getId)
                    .collect(Collectors.toSet());
            int fixed = 0;
            for (Job job : jobRepository.findAll()) {
                if (job.getPublishedAt() == null || !linkedInSources.contains(job.getSourceId())) {
                    continue;
                }
                Instant corrected = startOfDayInBrazil(job.getPublishedAt());
                if (!corrected.equals(job.getPublishedAt())) {
                    job.setPublishedAt(corrected);
                    jobRepository.save(job);
                    fixed++;
                }
            }
            if (fixed > 0) {
                log.info("Datas de publicação do LinkedIn: {} vagas ajustadas para o dia informado (horário de Brasília).", fixed);
            }
        };
    }

    /** Data gravada à meia-noite UTC (só o dia era conhecido) → início desse mesmo dia no Brasil; as demais não mudam. */
    static Instant startOfDayInBrazil(Instant publishedAt) {
        ZonedDateTime utc = publishedAt.atZone(ZoneOffset.UTC);
        if (!utc.toLocalTime().equals(LocalTime.MIDNIGHT)) {
            return publishedAt;
        }
        return utc.toLocalDate().atStartOfDay(PUBLICATION_ZONE).toInstant();
    }
}

