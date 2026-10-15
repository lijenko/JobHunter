package com.jobhunter.job.infrastructure;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    /**
     * Vagas expiradas pela política de retenção: publicadas (ou vistas pela primeira vez,
     * quando a fonte não informa a data de publicação) antes do corte; com {@code includeLowScore},
     * também as com score abaixo do mínimo (ou sem score). Vagas com candidatura nunca expiram.
     */
    @Query("""
            SELECT COUNT(j) FROM Job j
            WHERE (COALESCE(j.publishedAt, j.firstSeenAt) < :cutoff
                   OR (:includeLowScore = true AND (j.matchScore IS NULL OR j.matchScore < :minScore)))
              AND (:keepFavorites = false OR j.favorite = false)
              AND NOT EXISTS (SELECT 1 FROM JobApplication a WHERE a.jobId = j.id)
            """)
    long countExpired(@Param("cutoff") Instant cutoff,
                      @Param("minScore") int minScore,
                      @Param("includeLowScore") boolean includeLowScore,
                      @Param("keepFavorites") boolean keepFavorites);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM Job j
            WHERE (COALESCE(j.publishedAt, j.firstSeenAt) < :cutoff
                   OR (:includeLowScore = true AND (j.matchScore IS NULL OR j.matchScore < :minScore)))
              AND (:keepFavorites = false OR j.favorite = false)
              AND NOT EXISTS (SELECT 1 FROM JobApplication a WHERE a.jobId = j.id)
            """)
    int deleteExpired(@Param("cutoff") Instant cutoff,
                      @Param("minScore") int minScore,
                      @Param("includeLowScore") boolean includeLowScore,
                      @Param("keepFavorites") boolean keepFavorites);

    // ── Visibilidade: arquivadas (score baixo) e descartadas ficam fora das listagens padrão ──

    Page<Job> findByArchivedFalseAndDiscardedFalseAndFirstSeenAtAfter(Instant after, Pageable pageable);

    Page<Job> findByArchivedTrueAndDiscardedFalseAndFirstSeenAtAfter(Instant after, Pageable pageable);

    Page<Job> findByDiscardedTrueAndFirstSeenAtAfter(Instant after, Pageable pageable);

    @Query("""
            SELECT j FROM Job j
            WHERE j.archived = false AND j.discarded = false
              AND (LOWER(j.title) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.normalizedTitle) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.location) LIKE LOWER(CONCAT('%', :query, '%')))
            """)
    Page<Job> searchVisible(@Param("query") String query, Pageable pageable);

    long countByArchivedFalseAndDiscardedFalse();

    long countByArchivedFalseAndDiscardedFalseAndFirstSeenAtAfter(Instant after);

    long countByArchivedFalseAndDiscardedFalseAndMatchScoreGreaterThanEqual(int score);

    long countByArchivedTrue();

    long countByDiscardedTrue();

    // ── Encerramento ──

    @Query("SELECT j FROM Job j WHERE j.sourceId = :sourceId AND j.status IN ("
            + "com.jobhunter.job.domain.JobStatus.OPEN, com.jobhunter.job.domain.JobStatus.REPUBLISHED)")
    List<Job> findOpenBySource(@Param("sourceId") UUID sourceId);

    @Query("SELECT j FROM Job j WHERE j.lastSeenAt < :before AND j.status IN ("
            + "com.jobhunter.job.domain.JobStatus.OPEN, com.jobhunter.job.domain.JobStatus.REPUBLISHED)")
    List<Job> findOpenNotSeenSince(@Param("before") Instant before);
}

