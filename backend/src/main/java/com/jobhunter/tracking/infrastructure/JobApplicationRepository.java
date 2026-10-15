package com.jobhunter.tracking.infrastructure;

import com.jobhunter.tracking.domain.ApplicationStatus;
import com.jobhunter.tracking.domain.JobApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Candidaturas. Toda leitura feita em nome de um usuário filtra por {@code userId} (isolamento). */
public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    List<JobApplication> findByUserIdOrderByUpdatedAtDesc(UUID userId);

    Optional<JobApplication> findByIdAndUserId(UUID id, UUID userId);

    Optional<JobApplication> findFirstByUserIdAndJobId(UUID userId, UUID jobId);

    boolean existsByUserIdAndJobId(UUID userId, UUID jobId);

    List<JobApplication> findByUserIdAndJobIdNotNull(UUID userId);

    long countByUserIdAndStatusIn(UUID userId, Collection<ApplicationStatus> statuses);

    long countByUserIdAndAppliedAtIsNotNull(UUID userId);

    List<JobApplication> findByReminderSentFalseAndNextStepAtBefore(Instant before);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE JobApplication a SET a.jobId = :to WHERE a.jobId = :from")
    int reassignJob(@Param("from") UUID from, @Param("to") UUID to);
}