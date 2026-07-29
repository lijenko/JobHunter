package com.jobhunter.notification.infrastructure;

import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.domain.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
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
}

