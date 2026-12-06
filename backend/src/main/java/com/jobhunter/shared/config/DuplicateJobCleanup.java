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
 * Remove vagas duplicadas já existentes no banco, mantendo uma por grupo. Critérios, nesta ordem:
 * <ol>
 *   <li>mesma empresa + mesma chave de título + mesmo local — fica a melhor versão: link direto do ATS &gt;
 *       data de publicação conhecida &gt; descoberta mais antiga;</li>
 *   <li>mesmo link, em vagas sem id externo (fontes HTML cujo título mudava a cada dia) — mesma preferência;</li>
 *   <li>mesmo id externo no mesmo site (anúncio visto por duas buscas com título ou local editados) — fica a
 *       mais recente, que tem o título atual.</li>
 * </ol>
 * Dados da vaga e o estado de cada usuário (favorita, descarte, notificada), candidaturas e rótulos são
 * transferidos para a vaga mantida antes da remoção.
 */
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
                                        com.jobhunter.source.infrastructure.JobSourceRepository sources,
                                        com.jobhunter.company.infrastructure.CompanyRepository companies,
                                        JdbcTemplate jdbc, TransactionTemplate transactions) {
        return args -> transactions.executeWithoutResult(tx -> {
            Merger merger = new Merger(jobRepository, states, applications, jdbc);

            // Na "empresa" de um agregador (InfoJobs, oTrainee) o mesmo título é de empresas diferentes: lá
            // só o link identifica a vaga (etapa seguinte)
            java.util.Set<java.util.UUID> aggregators = companies.findAll().stream()
                    .filter(c -> "AGGREGATOR".equalsIgnoreCase(c.getCategory()))
                    .map(com.jobhunter.company.domain.Company::getId)
                    .collect(Collectors.toSet());
            int sameJob = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> !aggregators.contains(j.getCompanyId()))
                    .collect(Collectors.groupingBy(j -> j.getCompanyId() + "|" + normalizer.dedupKey(j.getTitle())
                            + "|" + normalizer.placeKey(j.getTitle(), j.getLocation()))), BEST_VERSION_FIRST);

            int sameLink = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> j.getExternalId() == null && j.getApplyUrl() != null)
                    .collect(Collectors.groupingBy(Job::getApplyUrl)), BEST_VERSION_FIRST);

            Map<java.util.UUID, com.jobhunter.source.domain.SourceType> typeBySource = sources.findAll().stream()
                    .collect(Collectors.toMap(com.jobhunter.source.domain.JobSource::getId,
                            com.jobhunter.source.domain.JobSource::getSourceType));
            int sameExternalId = merger.merge(jobRepository.findAll().stream()
                    .filter(j -> j.getExternalId() != null && typeBySource.containsKey(j.getSourceId()))
                    .collect(Collectors.groupingBy(j -> {
                        var type = typeBySource.get(j.getSourceId());
                        // Nos ATS por empresa o id só é único dentro da empresa
                        return type + "|" + j.getExternalId() + (type.hasSiteWideJobIds() ? "" : "|" + j.getCompanyId());
                    })), NEWEST_FIRST);

            int removed = sameJob + sameLink + sameExternalId;
            if (removed > 0) {
                log.info("Limpeza de duplicadas: {} vagas repetidas removidas ({} por empresa+título+local, "
                        + "{} pelo mesmo link, {} pelo mesmo id externo).", removed, sameJob, sameLink, sameExternalId);
            }
        });
    }

    /** Funde cada grupo de cópias na vaga preferida e remove as demais. */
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
            // As próximas etapas consultam o banco: grava as remoções antes
            jobRepository.flush();
            return removed;
        }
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