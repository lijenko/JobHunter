package com.jobhunter.salary.infrastructure;

import com.jobhunter.salary.domain.SalaryObservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SalaryObservationRepository extends JpaRepository<SalaryObservation, UUID> {

    List<SalaryObservation> findByObservedAtAfter(Instant since);

    @Modifying
    @Query("DELETE FROM SalaryObservation o WHERE o.observedAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
