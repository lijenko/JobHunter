package com.jobhunter.shared.config;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Configuration
public class DuplicateJobCleanup {
    private static final Logger log = LoggerFactory.getLogger(DuplicateJobCleanup.class);

    private static final Comparator<Job> BEST_VERSION_FIRST =
            Comparator.<Job>comparingInt(j -> j.getApplyUrl() != null && j.getApplyUrl().contains("linkedin.com") ? 1 : 0)
                    .thenComparingInt(j -> j.getPublishedAt() == null ? 1 : 0)
                    .thenComparing(Job::getFirstSeenAt);

    private static final Comparator<Job> NEWEST_FIRST = Comparator.comparing(Job::getFirstSeenAt).reversed();

    @Bean
    @Order(3)
    CommandLineRunner cleanupDuplicates(JobRepository jobRepository, JobNormalizer normalizer,
                                        UserJobStateRepository states, JobApplicationRepository applications,
                                        JobSourceRepository sources,
                                        CompanyRepository companies,
                                        JdbcTemplate jdbc, TransactionTemplate transactions) {
        return args -> transactions.executeWithoutResult(tx -> {
            Merger merger = new Merger(jobRepository, states, applications, jdbc);

            Set<UUID> aggregators = companies.findAll().stream()
                    .filter(c -> "AGGREGATOR".equalsIgnoreCase(c.getCategory()))
                    .map(Company::getId)
                    .collect(Collectors.toSet());
            int sameJob = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> !aggregators.contains(j.getCompanyId()))
                    .collect(Collectors.groupingBy(j -> j.getCompanyId() + "|" + normalizer.dedupKey(j.getTitle())
                            + "|" + normalizer.placeKey(j.getTitle(), j.getLocation()))), BEST_VERSION_FIRST);

            int sameLink = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> j.getExternalId() == null && j.getApplyUrl() != null)
                    .collect(Collectors.groupingBy(Job::getApplyUrl)), BEST_VERSION_FIRST);

            Map<UUID, SourceType> typeBySource = sources.findAll().stream()
                    .collect(Collectors.toMap(JobSource::getId,
                            JobSource::getSourceType));
            int sameExternalId = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> j.getExternalId() != null && typeBySource.containsKey(j.getSourceId()))
                    .collect(Collectors.groupingBy(j -> {
                        var type = typeBySource.get(j.getSourceId());
                        return type + "|" + j.getExternalId() + (type.hasSiteWideJobIds() ? "" : "|" + j.getCompanyId());
                    })), NEWEST_FIRST);

            int removed = sameJob + sameLink + sameExternalId;
            if (removed > 0) {
                log.info("Limpeza de duplicadas: {} vagas repetidas removidas ({} por empresa+título+local, "
                        + "{} pelo mesmo link, {} pelo mesmo id externo).", removed, sameJob, sameLink, sameExternalId);
            }
        });
    }

    private record Merger(JobRepository jobRepository, UserJobStateRepository states,
                          JobApplicationRepository applications, JdbcTemplate jdbc) {
        int merge(Map<String, List<Job>> groups, Comparator<Job> preference) {
            int removed = 0;
            for (List<Job> group : groups.values()) {
                if (group.size() < 2) continue;

                Job keep = group.stream().min(preference).orElseThrow();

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
            jobRepository.flush();
            return removed;
        }
    }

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