package com.jobhunter.feedback.infrastructure;

import com.jobhunter.feedback.domain.UserFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserFeedbackRepository extends JpaRepository<UserFeedback, UUID> {

    Optional<UserFeedback> findByUserIdAndJobId(UUID userId, UUID jobId);

    List<UserFeedback> findByUserIdOrderByUpdatedAtDesc(UUID userId);

    List<UserFeedback> findByUserIdAndJobIdIn(UUID userId, Collection<UUID> jobIds);

    long countByUserId(UUID userId);
}
