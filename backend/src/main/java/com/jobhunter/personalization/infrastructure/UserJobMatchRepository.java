package com.jobhunter.personalization.infrastructure;

import com.jobhunter.personalization.domain.UserJobKey;
import com.jobhunter.personalization.domain.UserJobMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserJobMatchRepository extends JpaRepository<UserJobMatch, UserJobKey> {

    Optional<UserJobMatch> findByUserIdAndJobId(UUID userId, UUID jobId);

    List<UserJobMatch> findByUserIdAndJobIdIn(UUID userId, Collection<UUID> jobIds);

    List<UserJobMatch> findByUserId(UUID userId);

    List<UserJobMatch> findByJobIdAndUrgentTrueAndVisibleTrue(UUID jobId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UserJobMatch m WHERE m.userId = :userId AND m.jobId = :jobId")
    int deleteOne(@Param("userId") UUID userId, @Param("jobId") UUID jobId);

    @Query("""
            SELECT COUNT(m) FROM UserJobMatch m, Job j
            WHERE m.jobId = j.id AND m.userId = :userId AND m.visible = true AND j.firstSeenAt > :after
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = m.jobId AND s.discarded = true)
            """)
    long countVisible(@Param("userId") UUID userId, @Param("after") Instant after);

    @Query("""
            SELECT COUNT(m) FROM UserJobMatch m
            WHERE m.userId = :userId AND m.visible = true AND m.score >= :score
              AND NOT EXISTS (SELECT 1 FROM UserJobState s WHERE s.userId = :userId AND s.jobId = m.jobId AND s.discarded = true)
            """)
    long countVisibleWithScoreAtLeast(@Param("userId") UUID userId, @Param("score") int score);

    long countByUserIdAndVisibleFalse(UUID userId);
}
