package com.jobhunter.shared.config;

import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Remove vagas duplicadas já existentes no banco (mesma empresa + mesma chave de título + mesmo local),
 * mantendo a melhor versão: link direto do ATS > data de publicação conhecida > descoberta mais antiga.
 * Dados da vaga e o estado de cada usuário (favorita, descarte, notificada), candidaturas e rótulos são
 * transferidos para a vaga mantida antes da remoção.
 */
@Configuration
public class DuplicateJobCleanup {

    private static final Logger log = LoggerFactory.getLogger(DuplicateJobCleanup.class);

    @Bean
    @Order(3)
    CommandLineRunner cleanupDuplicates(JobRepository jobRepository, JobNormalizer normalizer,
                                        UserJobStateRepository states, JobApplicationRepository applications,
                                        JdbcTemplate jdbc, TransactionTemplate transactions) {
        return args -> transactions.executeWithoutResult(tx -> {
            Map<String, List<Job>> groups = jobRepository.findAll().stream()
                    .collect(Collectors.groupingBy(j -> j.getCompanyId() + "|" + normalizer.dedupKey(j.getTitle())
                            + "|" + normalizer.cityKey(j.getLocation())));

            int removed = 0;
            for (List<Job> group : groups.values()) {
                if (group.size() < 2) continue;

                Job keep = group.stream().min(
                        Comparator.<Job>comparingInt(j -> j.getApplyUrl() != null && j.getApplyUrl().contains("linkedin.com") ? 1 : 0)
                                .thenComparingInt(j -> j.getPublishedAt() == null ? 1 : 0)
                                .thenComparing(Job::getFirstSeenAt)
                ).orElseThrow();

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
                    mergeStates(states, duplicate, keep);
                    applications.reassignJob(duplicate.getId(), keep.getId());
                    jdbc.update("UPDATE user_feedback f SET job_id = ? WHERE job_id = ? AND NOT EXISTS "
                            + "(SELECT 1 FROM user_feedback g WHERE g.user_id = f.user_id AND g.job_id = ?)",
                            keep.getId(), duplicate.getId(), keep.getId());
                    jdbc.update("UPDATE notifications SET job_id = ? WHERE job_id = ?", keep.getId(), duplicate.getId());
                    jobRepository.delete(duplicate);
                    removed++;
                }
                jobRepository.save(keep);
            }
            if (removed > 0) {
                log.info("Limpeza de duplicadas: {} vagas repetidas removidas.", removed);
            }
        });
    }

    /** Favorita/notificada em qualquer cópia = favorita/notificada na vaga mantida; descarte só se em todas. */
    private static void mergeStates(UserJobStateRepository states, Job duplicate, Job keep) {
        for (UserJobState from : states.findByJobId(duplicate.getId())) {
            UserJobState to = states.findByUserIdAndJobId(from.getUserId(), keep.getId()).orElse(null);
            if (to == null) {
                to = new UserJobState(from.getUserId(), keep.getId());
                to.setFavorite(from.isFavorite());
                to.setDiscarded(from.isDiscarded());
                to.setNotifiedAt(from.getNotifiedAt());
            } else {
                to.setFavorite(to.isFavorite() || from.isFavorite());
                to.setDiscarded(to.isDiscarded() && from.isDiscarded());
                Instant notified = to.getNotifiedAt() != null ? to.getNotifiedAt() : from.getNotifiedAt();
                to.setNotifiedAt(notified);
            }
            states.save(to);
        }
    }
}