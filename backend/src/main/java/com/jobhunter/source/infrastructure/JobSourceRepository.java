package com.jobhunter.source.infrastructure;

import com.jobhunter.source.domain.JobSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface JobSourceRepository extends JpaRepository<JobSource, UUID> {

    @Query("SELECT s FROM JobSource s WHERE s.active = true AND s.nextRunAt <= :now "
            + "ORDER BY CASE WHEN s.priority = true THEN 0 ELSE 1 END, s.nextRunAt")
    List<JobSource> findDueSources(@Param("now") Instant now);

    @Query("SELECT s FROM JobSource s WHERE s.active = true AND s.priority = true ORDER BY s.name")
    List<JobSource> findActivePrioritySources();

    List<JobSource> findByCompanyId(UUID companyId);
}

