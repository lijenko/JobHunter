package com.jobhunter.job.infrastructure;

import com.jobhunter.job.domain.JobPostingVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface JobPostingVersionRepository extends JpaRepository<JobPostingVersion, UUID> {

    List<JobPostingVersion> findByJobIdOrderByCapturedAtDesc(UUID jobId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM JobPostingVersion v WHERE NOT EXISTS (SELECT 1 FROM Job j WHERE j.id = v.jobId)")
    int deleteOrphans();
}
