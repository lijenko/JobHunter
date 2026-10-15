package com.jobhunter.profile.infrastructure;

import com.jobhunter.profile.domain.Resume;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResumeRepository extends JpaRepository<Resume, UUID> {
    List<Resume> findByProfileIdOrderByUploadedAtDesc(UUID profileId);

    Optional<Resume> findFirstByProfileIdOrderByUploadedAtDesc(UUID profileId);
}
