package com.example.aquaventure.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.aquaventure.entity.*;

public interface SurfConditionSnapshotRepository extends JpaRepository<SurfConditionSnapshot, Long>, JpaSpecificationExecutor<SurfConditionSnapshot> {

    List<SurfConditionSnapshot> findByLocationIdAndForecastDateGreaterThanEqualOrderByForecastDateAsc(Long locationId, LocalDate from);

    Optional<SurfConditionSnapshot> findByLocationIdAndForecastDate(Long locationId, LocalDate date);

    Optional<SurfConditionSnapshot> findFirstByLocationIdAndForecastDateLessThanEqualOrderByForecastDateDesc(Long locationId, LocalDate date);
}
