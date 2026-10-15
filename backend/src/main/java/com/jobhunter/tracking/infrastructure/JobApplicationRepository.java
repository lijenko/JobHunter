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

public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    List<JobApplication> findAllByOrderByUpdatedAtDesc();

    Optional<JobApplication> findFirstByJobId(UUID jobId);

    List<JobApplication> findByJobIdIn(Collection<UUID> jobIds);

    long countByStatusIn(Collection<ApplicationStatus> statuses);

    long countByAppliedAtIsNotNull();

    List<JobApplication> findByReminderSentFalseAndNextStepAtBefore(Instant before);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE JobApplication a SET a.jobId = :to WHERE a.jobId = :from")
    int reassignJob(@Param("from") UUID from, @Param("to") UUID to);
}
