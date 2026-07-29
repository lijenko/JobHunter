package com.jobhunter.collection.infrastructure;

import com.jobhunter.collection.domain.CollectionRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CollectionRunRepository extends JpaRepository<CollectionRun, UUID> {
    List<CollectionRun> findTop20BySourceIdOrderByStartedAtDesc(UUID sourceId);
}

