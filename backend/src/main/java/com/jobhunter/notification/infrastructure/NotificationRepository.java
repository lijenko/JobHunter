package com.jobhunter.notification.infrastructure;

import com.jobhunter.job.domain.Job;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.domain.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    @Query("""
            SELECT n FROM Notification n
            WHERE n.status IN (com.jobhunter.notification.domain.NotificationStatus.PENDING,
                               com.jobhunter.notification.domain.NotificationStatus.RETRYING)
              AND n.nextAttemptAt <= :now
            ORDER BY n.createdAt ASC
            """)
    List<Notification> findDueNotifications(@Param("now") Instant now);

    long countByStatus(NotificationStatus status);

    long countByUserIdAndStatus(UUID userId, NotificationStatus status);

    boolean existsByDedupeKey(String dedupeKey);

    @Query("""
            SELECT j FROM Notification n, Job j
            WHERE n.jobId = j.id AND n.userId = :userId AND j.companyId = :companyId
            """)
    List<Job> findNotifiedJobsOfCompany(@Param("userId") UUID userId,
                                                                 @Param("companyId") UUID companyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.jobId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM Job j WHERE j.id = n.jobId)")
    int deleteOrphans();
}

