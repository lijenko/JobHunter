package com.jobhunter.source.infrastructure;

import com.jobhunter.source.domain.JobSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface JobSourceRepository extends JpaRepository<JobSource, UUID> {

    @Query("SELECT s FROM JobSource s WHERE s.active = true AND s.nextRunAt <= :now")
    List<JobSource> findDueSources(@Param("now") Instant now);

    List<JobSource> findByCompanyId(UUID companyId);
}

