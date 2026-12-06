package com.jobhunter.ai.infrastructure;

import com.jobhunter.ai.domain.AiAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AiAnalysisRepository extends JpaRepository<AiAnalysis, UUID> {

    Optional<AiAnalysis> findFirstByInputHashAndStatusOrderByCreatedAtDesc(String inputHash, String status);

    @Query("""
            SELECT COALESCE(SUM(COALESCE(a.inputTokens, 0)), 0) FROM AiAnalysis a WHERE a.createdAt >= :since
            """)
    long inputTokensSince(@Param("since") Instant since);

    @Query("""
            SELECT COALESCE(SUM(COALESCE(a.outputTokens, 0)), 0) FROM AiAnalysis a WHERE a.createdAt >= :since
            """)
    long outputTokensSince(@Param("since") Instant since);

    long countByCreatedAtGreaterThanEqualAndStatus(Instant since, String status);

    long countByStatusAndAnalysisType(String status, String analysisType);
}
