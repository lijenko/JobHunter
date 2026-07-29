package com.jobhunter.job.infrastructure;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {

    Optional<Job> findBySourceIdAndExternalId(UUID sourceId, String externalId);

    Optional<Job> findByIdentityHash(String identityHash);

    Page<Job> findByStatus(JobStatus status, Pageable pageable);

    @Query("""
            SELECT j FROM Job j
            WHERE LOWER(j.title) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(j.normalizedTitle) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(j.location) LIKE LOWER(CONCAT('%', :query, '%'))
            """)
    Page<Job> search(@Param("query") String query, Pageable pageable);

    Page<Job> findByFirstSeenAtAfter(java.time.Instant after, Pageable pageable);

    /** Dedup entre fontes: mesma empresa + mesmo título normalizado já notificado. */
    boolean existsByCompanyIdAndNormalizedTitleIgnoreCaseAndNotifiedTrue(UUID companyId, String normalizedTitle);

    List<Job> findByCompanyId(UUID companyId);

    List<Job> findByNotifiedFalseAndMatchScoreGreaterThanEqual(int minimumScore);

    long countByStatus(JobStatus status);
}

