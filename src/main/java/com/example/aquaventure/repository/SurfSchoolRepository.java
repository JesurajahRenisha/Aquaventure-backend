package com.example.aquaventure.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfSchool;

public interface SurfSchoolRepository extends JpaRepository<SurfSchool, Long>, JpaSpecificationExecutor<SurfSchool> {

    Optional<SurfSchool> findByOwnerId(Long ownerId);

    Page<SurfSchool> findByStatus(SchoolStatus status, Pageable pageable);

    long countByStatus(SchoolStatus status);

    long countByStatusAndDeletedAtIsNull(SchoolStatus status);

    long countByDeletedAtIsNull();

    long countByCreatedAtBeforeAndDeletedAtIsNull(java.time.Instant before);

    long countByStatusAndCreatedAtBeforeAndDeletedAtIsNull(SchoolStatus status, java.time.Instant before);

    java.util.List<SurfSchool> findTop5ByStatusAndDeletedAtIsNullOrderByCreatedAtDesc(SchoolStatus status);

    java.util.Optional<SurfSchool> findByNameIgnoreCase(String name);
}
