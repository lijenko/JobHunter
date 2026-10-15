package com.jobhunter.profile.infrastructure;

import com.jobhunter.profile.domain.Skill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SkillRepository extends JpaRepository<Skill, UUID> {
    List<Skill> findByProfileIdOrderByNameAsc(UUID profileId);
}
