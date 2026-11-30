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

public interface SurferAchievementRepository extends JpaRepository<SurferAchievement, Long>, JpaSpecificationExecutor<SurferAchievement> {

    List<SurferAchievement> findBySurferId(Long surferId);

    boolean existsBySurferIdAndAchievementCode(Long surferId, AchievementCode code);
}
