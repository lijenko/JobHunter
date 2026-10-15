package com.jobhunter.personalization.infrastructure;

import com.jobhunter.personalization.domain.UserJobKey;
import com.jobhunter.personalization.domain.UserJobState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserJobStateRepository extends JpaRepository<UserJobState, UserJobKey> {

    Optional<UserJobState> findByUserIdAndJobId(UUID userId, UUID jobId);

    List<UserJobState> findByUserIdAndJobIdIn(UUID userId, Collection<UUID> jobIds);

    List<UserJobState> findByJobId(UUID jobId);

    List<UserJobState> findByUserId(UUID userId);

    long countByUserIdAndDiscardedTrue(UUID userId);
}
