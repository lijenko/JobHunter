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

/**
 * Vagas GLOBAIS (iguais para todos os usuários). O que é individual — score, visibilidade, favorita,
 * descarte, notificação — fica em user_job_matches / user_job_states; as consultas "ForUser" juntam os dois.
 * Nas consultas paginadas, o alias da vaga é {@code j} e o da avaliação é {@code m} (para ordenar por m.score).
 */
public interface JobRepository extends JpaRepository<Job, UUID> {

    Optional<Job> findBySourceIdAndExternalId(UUID sourceId, String externalId);

    Optional<Job> findByIdentityHash(String identityHash);

    /**
     * A mesma vaga vista por OUTRA busca do mesmo tipo de fonte (ex.: duas buscas do LinkedIn): o id externo é
     * do site, não da busca. Mais antiga primeiro.
     */
    @Query("""
            SELECT j FROM Job j, JobSource s
            WHERE s.id = j.sourceId AND s.sourceType = :sourceType AND j.externalId = :externalId
            ORDER BY j.firstSeenAt ASC
            """)
    List<Job> findByExternalIdAndSourceType(@Param("externalId") String externalId,
                                            @Param("sourceType") com.jobhunter.source.domain.SourceType sourceType);

    /** Vagas com o mesmo link (identidade das fontes sem id externo, como as HTML). Mais antiga primeiro. */
    List<Job> findByApplyUrlOrderByFirstSeenAtAsc(String applyUrl);

    Page<Job> findByFirstSeenAtAfter(Instant after, Pageable pageable);

    List<Job> findByFirstSeenAtAfter(Instant after);

    List<Job> findByCompanyId(UUID companyId);

    long countByStatus(JobStatus status);

    // ── Retenção ──

    /**
     * Vagas expiradas: publicadas (ou vistas pela primeira vez, sem data de publicação) antes do corte.
     * Nunca expiram: favoritas de algum usuário (com keepFavorites) e vagas com candidatura.
     */
    @Query("""
            SELECT COUNT(j) FROM Job j
            WHERE COALESCE(j.publishedAt, j.firstSeenAt) < :cutoff
              AND (:keepFavorites = false OR NOT EXISTS
                   (SELECT 1 FROM UserJobState s WHERE s.jobId = j.id AND s.favorite = true))
              AND NOT EXISTS (SELECT 1 FROM JobApplication a WHERE a.jobId = j.id)
            """)
    long countExpired(@Param("cutoff") Instant cutoff, @Param("keepFavorites") boolean keepFavorites);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM Job j
            WHERE COALESCE(j.publishedAt, j.firstSeenAt) < :cutoff
              AND (:keepFavorites = false OR NOT EXISTS
                   (SELECT 1 FROM UserJobState s WHERE s.jobId = j.id AND s.favorite = true))
              AND NOT EXISTS (SELECT 1 FROM JobApplication a WHERE a.jobId = j.id)
            """)
    int deleteExpired(@Param("cutoff") Instant cutoff, @Param("keepFavorites") boolean keepFavorites);

    // ── Listagens por usuário ──

    @Query(value = """
            SELECT j FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = true AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """,
            countQuery = """
            SELECT COUNT(j) FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = true AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """)
    Page<Job> findVisibleForUser(@Param("userId") UUID userId, @Param("after") Instant after, Pageable pageable);

    @Query(value = """
            SELECT j FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = false AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """,
            countQuery = """
            SELECT COUNT(j) FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = false AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """)
    Page<Job> findHiddenForUser(@Param("userId") UUID userId, @Param("after") Instant after, Pageable pageable);

    @Query(value = """
            SELECT j FROM Job j, UserJobState s
            WHERE s.jobId = j.id AND s.userId = :userId AND s.discarded = true AND j.firstSeenAt > :after
            """,
            countQuery = """
            SELECT COUNT(j) FROM Job j, UserJobState s
            WHERE s.jobId = j.id AND s.userId = :userId AND s.discarded = true AND j.firstSeenAt > :after
            """)
    Page<Job> findDiscardedForUser(@Param("userId") UUID userId, @Param("after") Instant after, Pageable pageable);

    @Query(value = """
            SELECT j FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = true
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
              AND (LOWER(j.title) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.normalizedTitle) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.location) LIKE LOWER(CONCAT('%', :query, '%')))
            """,
            countQuery = """
            SELECT COUNT(j) FROM Job j, UserJobMatch m
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = true
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
              AND (LOWER(j.title) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.normalizedTitle) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.location) LIKE LOWER(CONCAT('%', :query, '%')))
            """)
    Page<Job> searchVisibleForUser(@Param("userId") UUID userId, @Param("query") String query, Pageable pageable);

    // Mesmas listagens ordenadas pela nota DO USUÁRIO (ORDER BY explícito: o alias m não é o da raiz)

    String VISIBLE_WHERE = """
            m.jobId = j.id AND m.userId = :userId AND m.visible = true AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """;

    @Query(value = "SELECT j FROM Job j, UserJobMatch m WHERE " + VISIBLE_WHERE + " ORDER BY m.score DESC, j.firstSeenAt DESC",
            countQuery = "SELECT COUNT(j) FROM Job j, UserJobMatch m WHERE " + VISIBLE_WHERE)
    Page<Job> findVisibleForUserByScore(@Param("userId") UUID userId, @Param("after") Instant after, Pageable pageable);

    /** Igual a {@link #findVisibleForUserByScore}, só das empresas informadas (busca por empresa no radar). */
    @Query(value = "SELECT j FROM Job j, UserJobMatch m WHERE " + VISIBLE_WHERE
            + " AND j.companyId IN :companyIds ORDER BY m.score DESC, j.firstSeenAt DESC",
            countQuery = "SELECT COUNT(j) FROM Job j, UserJobMatch m WHERE " + VISIBLE_WHERE + " AND j.companyId IN :companyIds")
    Page<Job> findVisibleForUserByScoreInCompanies(@Param("userId") UUID userId, @Param("after") Instant after,
                                                    @Param("companyIds") java.util.Collection<UUID> companyIds,
                                                    Pageable pageable);

    String HIDDEN_WHERE = """
            m.jobId = j.id AND m.userId = :userId AND m.visible = false AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
            """;

    @Query(value = "SELECT j FROM Job j, UserJobMatch m WHERE " + HIDDEN_WHERE + " ORDER BY m.score DESC, j.firstSeenAt DESC",
            countQuery = "SELECT COUNT(j) FROM Job j, UserJobMatch m WHERE " + HIDDEN_WHERE)
    Page<Job> findHiddenForUserByScore(@Param("userId") UUID userId, @Param("after") Instant after, Pageable pageable);

    String SEARCH_WHERE = """
            m.jobId = j.id AND m.userId = :userId AND m.visible = true
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = j.id AND s.discarded = true)
              AND (LOWER(j.title) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.normalizedTitle) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(j.location) LIKE LOWER(CONCAT('%', :query, '%')))
            """;

    @Query(value = "SELECT j FROM Job j, UserJobMatch m WHERE " + SEARCH_WHERE + " ORDER BY m.score DESC, j.firstSeenAt DESC",
            countQuery = "SELECT COUNT(j) FROM Job j, UserJobMatch m WHERE " + SEARCH_WHERE)
    Page<Job> searchVisibleForUserByScore(@Param("userId") UUID userId, @Param("query") String query, Pageable pageable);
    // ── Encerramento ──

    @Query("SELECT j FROM Job j WHERE j.sourceId = :sourceId AND j.status IN ("
            + "com.jobhunter.job.domain.JobStatus.OPEN, com.jobhunter.job.domain.JobStatus.REPUBLISHED)")
    List<Job> findOpenBySource(@Param("sourceId") UUID sourceId);

    @Query("SELECT j FROM Job j WHERE j.lastSeenAt < :before AND j.status IN ("
            + "com.jobhunter.job.domain.JobStatus.OPEN, com.jobhunter.job.domain.JobStatus.REPUBLISHED)")
    List<Job> findOpenNotSeenSince(@Param("before") Instant before);

    // ── Camada de IA ──

    String AI_PENDING_FROM = """
            FROM jobs j
            LEFT JOIN (SELECT job_id, MAX(score) AS best FROM user_job_matches GROUP BY job_id) m ON m.job_id = j.id
            WHERE j.status IN ('OPEN', 'REPUBLISHED')
              AND (j.ai_content_hash IS NULL OR j.ai_content_hash <> j.content_hash)
              AND j.ai_failures < 3
              AND COALESCE(m.best, -1) >= :minScore
            """;

    /** Vagas abertas ainda sem leitura da IA para o conteúdo atual — as de maior nota (de algum usuário) primeiro. */
    @Query(value = "SELECT j.id " + AI_PENDING_FROM + " ORDER BY COALESCE(m.best, -1) DESC, j.first_seen_at DESC LIMIT :limit",
            nativeQuery = true)
    List<UUID> findAiCandidates(@Param("minScore") int minScore, @Param("limit") int limit);

    @Query(value = "SELECT COUNT(*) " + AI_PENDING_FROM, nativeQuery = true)
    long countAiPending(@Param("minScore") int minScore);

    @Query("SELECT COUNT(j) FROM Job j WHERE j.aiContentHash IS NOT NULL AND j.aiContentHash = j.contentHash")
    long countAiAnalyzed();

    /** Vagas recentes ainda sem leitura da IA cujo prazo de espera do alerta acabou (ou que a IA não consegue ler). */
    @Query("""
            SELECT j FROM Job j
            WHERE j.status IN (com.jobhunter.job.domain.JobStatus.OPEN, com.jobhunter.job.domain.JobStatus.REPUBLISHED)
              AND j.firstSeenAt > :since
              AND (j.aiContentHash IS NULL OR j.aiContentHash <> j.contentHash)
              AND (j.firstSeenAt < :graceLimit OR j.aiFailures >= 3)
            """)
    List<Job> findAwaitingAiAlert(@Param("since") Instant since, @Param("graceLimit") Instant graceLimit);
}