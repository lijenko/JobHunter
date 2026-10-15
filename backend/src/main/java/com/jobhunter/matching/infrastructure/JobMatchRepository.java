package com.jobhunter.matching.infrastructure;

import com.jobhunter.matching.domain.JobMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JobMatchRepository extends JpaRepository<JobMatch, UUID> {

    Optional<JobMatch> findFirstByJobIdOrderByCreatedAtDesc(UUID jobId);

    List<JobMatch> findByJobIdOrderByCreatedAtDesc(UUID jobId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM JobMatch m WHERE NOT EXISTS (SELECT 1 FROM Job j WHERE j.id = m.jobId)")
    int deleteOrphans();
}
