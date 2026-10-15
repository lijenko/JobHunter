package com.jobhunter.profile.infrastructure;

import com.jobhunter.profile.domain.WorkExperience;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkExperienceRepository extends JpaRepository<WorkExperience, UUID> {
    List<WorkExperience> findByProfileIdOrderByStartDateDesc(UUID profileId);
}
