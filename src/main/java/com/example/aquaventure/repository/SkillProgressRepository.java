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

public interface SkillProgressRepository extends JpaRepository<SkillProgress, Long>, JpaSpecificationExecutor<SkillProgress> {

    List<SkillProgress> findBySurferIdOrderByRecordedAtAsc(Long surferId);

    List<SkillProgress> findBySurferIdAndRecordedAtAfterOrderByRecordedAtAsc(Long surferId, Instant from);

    Optional<SkillProgress> findFirstBySurferIdOrderByRecordedAtDesc(Long surferId);

    Optional<SkillProgress> findFirstBySurferIdAndRecordedAtBeforeOrderByRecordedAtDesc(Long surferId, Instant before);

    boolean existsBySurferIdAndSkillLevelNot(Long surferId, SkillLevel level);
}
