package com.jobhunter.profile.infrastructure;

import com.jobhunter.profile.domain.CandidateProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CandidateProfileRepository extends JpaRepository<CandidateProfile, UUID> {

    Optional<CandidateProfile> findFirstByOrderByCreatedAtAsc();

    Optional<CandidateProfile> findFirstByUserIdOrderByCreatedAtAsc(UUID userId);
}