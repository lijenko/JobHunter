package com.jobhunter.shared.config;

import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Remove vagas duplicadas já existentes no banco (mesma empresa + mesma chave
 * de título), mantendo a melhor versão: link direto do ATS > data de publicação
 * conhecida > maior score > descoberta mais antiga. Dados são mesclados antes
 * da remoção e a flag notified é preservada para nunca notificar de novo.
 */
@Configuration
public class DuplicateJobCleanup {

    private static final Logger log = LoggerFactory.getLogger(DuplicateJobCleanup.class);

    @Bean
    @Order(3)
    CommandLineRunner cleanupDuplicates(JobRepository jobRepository, JobNormalizer normalizer) {
        return args -> {
            Map<String, List<Job>> groups = jobRepository.findAll().stream()
                    .collect(Collectors.groupingBy(j -> j.getCompanyId() + "|" + normalizer.dedupKey(j.getTitle())));

            int removed = 0;
            for (List<Job> group : groups.values()) {
                if (group.size() < 2) continue;

                Job keep = group.stream().min(
                        Comparator.<Job>comparingInt(j -> j.getApplyUrl() != null && j.getApplyUrl().contains("linkedin.com") ? 1 : 0)
                                .thenComparingInt(j -> j.getPublishedAt() == null ? 1 : 0)
                                .thenComparing(j -> -(j.getMatchScore() == null ? 0 : j.getMatchScore()))
                                .thenComparing(Job::getFirstSeenAt)
                ).orElseThrow();

                boolean anyNotified = group.stream().anyMatch(Job::isNotified);
                boolean anyFavorite = group.stream().anyMatch(Job::isFavorite);
                keep.setNotified(keep.isNotified() || anyNotified);
                keep.setFavorite(keep.isFavorite() || anyFavorite);

                for (Job duplicate : group) {
                    if (duplicate.getId().equals(keep.getId())) continue;
                    if (keep.getPublishedAt() == null && duplicate.getPublishedAt() != null) {
                        keep.setPublishedAt(duplicate.getPublishedAt());
                    }
                    if (keep.getDescription() == null && duplicate.getDescription() != null) {
                        keep.setDescription(duplicate.getDescription());
                    }
                    if (keep.getSalaryInfo() == null && duplicate.getSalaryInfo() != null) {
                        keep.setSalaryInfo(duplicate.getSalaryInfo());
                    }
                    if (keep.getBenefits() == null && duplicate.getBenefits() != null) {
                        keep.setBenefits(duplicate.getBenefits());
                    }
                    jobRepository.delete(duplicate);
                    removed++;
                }
                jobRepository.save(keep);
            }
            if (removed > 0) {
                log.info("Limpeza de duplicadas: {} vagas repetidas removidas.", removed);
            }
        };
    }
}

