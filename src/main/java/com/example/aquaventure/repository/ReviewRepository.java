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

public interface ReviewRepository extends JpaRepository<Review, Long>, JpaSpecificationExecutor<Review> {

    Optional<Review> findByBookingId(Long bookingId);

    boolean existsByBookingId(Long bookingId);

    Page<Review> findBySchoolIdAndHiddenFalse(Long schoolId, Pageable pageable);

    List<Review> findBySchoolIdAndHiddenFalseOrderByCreatedAtDesc(Long schoolId);

    @Query("select avg(r.rating) from Review r where r.school.id = :schoolId and r.hidden = false")
    Double averageForSchool(@Param("schoolId") Long schoolId);

    @Query("select count(r) from Review r where r.school.id = :schoolId and r.hidden = false")
    long countForSchool(@Param("schoolId") Long schoolId);

    @Query("select avg(r.rating) from Review r where r.lesson.id = :lessonId and r.hidden = false")
    Double averageForLesson(@Param("lessonId") Long lessonId);

    @Query("select avg(r.rating) from Review r where r.surfer.id = :surferId")
    Double averageForSurfer(@Param("surferId") Long surferId);

    @Query("select avg(r.rating) from Review r where r.hidden = false")
    Double averageOverall();

    @Query("select avg(r.rating) from Review r where r.hidden = false and r.createdAt < :before")
    Double averageOverallBefore(@Param("before") Instant before);

    @Query("select r.school.id, avg(r.rating), count(r) from Review r where r.hidden = false group by r.school.id")
    List<Object[]> averagesBySchool();
}
