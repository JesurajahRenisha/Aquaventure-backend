package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.discovery.SchoolCompareDto;
import com.example.aquaventure.dto.discovery.SchoolDetailPublicDto;
import com.example.aquaventure.dto.discovery.SchoolSummaryPublicDto;
import com.example.aquaventure.dto.portal.ReviewDto;
import com.example.aquaventure.entity.Equipment;
import com.example.aquaventure.entity.EquipmentStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.LessonSlotStatus;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.Review;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.LessonSlotMapper;
import com.example.aquaventure.mapper.SchoolDiscoveryMapper;
import com.example.aquaventure.repository.EquipmentRepository;
import com.example.aquaventure.repository.InstructorRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.spec.LessonSpecifications;
import com.example.aquaventure.repository.spec.Specs;
import com.example.aquaventure.repository.spec.SurfSchoolSpecifications;

/** Surfer-facing school discovery. Only APPROVED, non-deleted schools and their ACTIVE lessons are visible. */
@Service
public class SurfSchoolSearchService {

    private final SurfSchoolRepository surfSchoolRepository;
    private final LessonRepository lessonRepository;
    private final InstructorRepository instructorRepository;
    private final EquipmentRepository equipmentRepository;
    private ReviewRepository reviewRepository;
    private LessonSlotRepository lessonSlotRepository;

    public SurfSchoolSearchService(SurfSchoolRepository surfSchoolRepository, LessonRepository lessonRepository,
                                    InstructorRepository instructorRepository, EquipmentRepository equipmentRepository) {
        this.surfSchoolRepository = surfSchoolRepository;
        this.lessonRepository = lessonRepository;
        this.instructorRepository = instructorRepository;
        this.equipmentRepository = equipmentRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCollaborators(ReviewRepository reviewRepository, LessonSlotRepository lessonSlotRepository) {
        this.reviewRepository = reviewRepository;
        this.lessonSlotRepository = lessonSlotRepository;
    }

    @Transactional(readOnly = true)
    public Page<SchoolSummaryPublicDto> search(Long locationId, SkillLevel skillLevel, LessonType lessonType,
                                                BigDecimal minPrice, BigDecimal maxPrice, LocalDate date,
                                                String sort, Pageable pageable) {
        return search(null, locationId, skillLevel, lessonType, minPrice, maxPrice, date, sort, pageable);
    }

    /**
     * @param sort name_asc (default), name_desc, price_asc, price_desc, rating_desc (legacy "name"/"price"/"rating" too)
     */
    @Transactional(readOnly = true)
    public Page<SchoolSummaryPublicDto> search(String q, Long locationId, SkillLevel skillLevel, LessonType lessonType,
                                                BigDecimal minPrice, BigDecimal maxPrice, LocalDate date,
                                                String sort, Pageable pageable) {
        Specification<SurfSchool> spec = Specification.<SurfSchool>where(SurfSchoolSpecifications.isApproved())
                .and(Specs.isNull("deletedAt"))
                .and(Specs.search(q, "name"))
                .and(SurfSchoolSpecifications.hasLocation(locationId))
                .and(SurfSchoolSpecifications.hasMatchingLesson(lessonType, skillLevel, minPrice, maxPrice))
                .and(SurfSchoolSpecifications.availableOn(date));
        // The directory is small, so we sort and paginate in memory (price and rating live on other tables).
        Map<Long, double[]> ratings = ratings();
        List<SchoolSummaryPublicDto> dtos = surfSchoolRepository.findAll(spec, Sort.by("name").ascending()).stream()
                .map(school -> toSummary(school, ratings))
                .sorted(comparator(sort))
                .toList();
        Pageable p = pageable == null ? PageRequest.of(0, 12) : pageable;
        return paginate(dtos, p);
    }

    private Comparator<SchoolSummaryPublicDto> comparator(String sort) {
        Comparator<SchoolSummaryPublicDto> byName = Comparator.comparing(SchoolSummaryPublicDto::getName,
                String.CASE_INSENSITIVE_ORDER);
        Comparator<SchoolSummaryPublicDto> byPrice = Comparator.comparing(SchoolSummaryPublicDto::getMinPrice,
                Comparator.nullsLast(Comparator.naturalOrder()));
        return switch (sort == null ? "name_asc" : sort.toLowerCase()) {
            case "name_desc" -> byName.reversed();
            case "price", "price_asc" -> byPrice.thenComparing(byName);
            case "price_desc" -> Comparator.comparing(SchoolSummaryPublicDto::getMinPrice,
                    Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder())).thenComparing(byName);
            case "rating", "rating_desc" -> Comparator.comparing(SchoolSummaryPublicDto::getRating,
                    Comparator.nullsLast(Comparator.<Double>reverseOrder())).thenComparing(byName);
            default -> byName;
        };
    }

    private SchoolSummaryPublicDto toSummary(SurfSchool school, Map<Long, double[]> ratings) {
        List<Lesson> lessons = activeLessons(school.getId());
        SchoolSummaryPublicDto dto = SchoolDiscoveryMapper.toSummaryPublicDto(school, lessons);
        dto.setCoverImageUrl(school.getCoverImageUrl());
        dto.setRegion(school.getRegion());
        dto.setCategory(school.getCategory());
        double[] r = ratings.get(school.getId());
        dto.setRating(r == null ? null : Math.round(r[0] * 10) / 10.0);
        dto.setReviewCount(r == null ? 0 : (long) r[1]);
        dto.setLessonCount(lessons.size());
        dto.setSkillLevels(lessons.stream().map(Lesson::getSkillLevel).collect(Collectors.toSet()));
        return dto;
    }

    @Transactional(readOnly = true)
    public SchoolDetailPublicDto getPublicDetail(Long id) {
        SurfSchool school = getApprovedOrThrow(id);
        List<Lesson> lessons = activeLessons(id);
        SchoolDetailPublicDto dto = SchoolDiscoveryMapper.toDetailPublicDto(school,
                instructorRepository.findBySchoolIdAndActiveTrue(id), lessons, visibleEquipment(id));
        dto.setCoverImageUrl(school.getCoverImageUrl());
        dto.setRegion(school.getRegion());
        dto.setCategory(school.getCategory());
        dto.setContactPersonName(school.getContactPersonName());
        dto.setInstagramUrl(school.getInstagramUrl());
        dto.setFacebookUrl(school.getFacebookUrl());
        dto.setWebsiteUrl(school.getWebsiteUrl());
        dto.setOpeningTime(school.getOpeningTime());
        dto.setClosingTime(school.getClosingTime());
        dto.setLocationIds(school.getLocations().stream().map(l -> l.getId()).toList());
        if (reviewRepository != null) {
            List<Review> reviews = reviewRepository.findBySchoolIdAndHiddenFalseOrderByCreatedAtDesc(id);
            dto.setReviewCount(reviews.size());
            dto.setRating(reviews.isEmpty() ? null
                    : Math.round(reviews.stream().mapToInt(Review::getRating).average().orElse(0) * 10) / 10.0);
            dto.setReviews(reviews.stream().limit(20).map(ReviewDto::of).toList());
            Map<Integer, Long> breakdown = new LinkedHashMap<>();
            for (int star = 5; star >= 1; star--) {
                int s = star;
                breakdown.put(star, reviews.stream().filter(r -> r.getRating() == s).count());
            }
            dto.setRatingBreakdown(breakdown);
        }
        if (lessonSlotRepository != null) {
            Instant now = Instant.now();
            List<Long> lessonIds = lessons.stream().map(Lesson::getId).toList();
            List<LessonSlot> slots = lessonIds.isEmpty() ? List.of() : lessonSlotRepository.findAll(
                    Specs.<LessonSlot>eq("status", LessonSlotStatus.OPEN)
                            .and((root, query, cb) -> root.get("lesson").get("id").in(lessonIds))
                            .and((root, query, cb) -> cb.between(root.get("startTime"), now, now.plus(21, ChronoUnit.DAYS))),
                    Sort.by("startTime"));
            dto.setUpcomingSlots(slots.stream().filter(s -> s.getBookedCount() < s.getCapacity())
                    .map(LessonSlotMapper::toDto).toList());
        }
        return dto;
    }

    @Transactional(readOnly = true)
    public List<SchoolCompareDto> compare(List<Long> ids) {
        Map<Long, double[]> ratings = ratings();
        return ids.stream()
                .map(surfSchoolRepository::findById)
                .flatMap(java.util.Optional::stream)
                .filter(school -> school.getStatus() == SchoolStatus.APPROVED && school.getDeletedAt() == null)
                .map(school -> {
                    List<Lesson> lessons = activeLessons(school.getId());
                    List<Equipment> equipment = visibleEquipment(school.getId());
                    SchoolCompareDto dto = SchoolDiscoveryMapper.toCompareDto(school,
                            instructorRepository.findBySchoolIdAndActiveTrue(school.getId()), lessons, equipment);
                    double[] r = ratings.get(school.getId());
                    dto.setRating(r == null ? null : Math.round(r[0] * 10) / 10.0);
                    dto.setReviewCount(r == null ? 0 : (long) r[1]);
                    dto.setLogoUrl(school.getLogoUrl());
                    dto.setCoverImageUrl(school.getCoverImageUrl());
                    dto.setRegion(school.getRegion());
                    dto.setEquipmentNames(equipment.stream().map(Equipment::getName).distinct().toList());
                    dto.setOpeningTime(school.getOpeningTime());
                    dto.setClosingTime(school.getClosingTime());
                    dto.setLessonCount(lessons.size());
                    return dto;
                })
                .toList();
    }

    private SurfSchool getApprovedOrThrow(Long id) {
        SurfSchool school = surfSchoolRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("School not found: " + id));
        if (school.getStatus() != SchoolStatus.APPROVED || school.getDeletedAt() != null) {
            throw new ResourceNotFoundException("School not found: " + id);
        }
        return school;
    }

    private List<Lesson> activeLessons(Long schoolId) {
        return lessonRepository.findAll(Specs.<Lesson>eq("school.id", schoolId)
                .and(Specs.eq("active", true))
                .and(LessonSpecifications.atActiveLocation()), Sort.by("price"));
    }

    private List<Equipment> visibleEquipment(Long schoolId) {
        return equipmentRepository.findBySchoolIdAndAvailableTrue(schoolId).stream()
                .filter(e -> e.getStatus() != EquipmentStatus.MAINTENANCE).toList();
    }

    /** schoolId → [average rating, review count]. */
    private Map<Long, double[]> ratings() {
        Map<Long, double[]> map = new HashMap<>();
        if (reviewRepository != null) {
            for (Object[] row : reviewRepository.averagesBySchool()) {
                map.put((Long) row[0], new double[]{((Number) row[1]).doubleValue(), ((Number) row[2]).doubleValue()});
            }
        }
        return map;
    }

    private Page<SchoolSummaryPublicDto> paginate(List<SchoolSummaryPublicDto> all, Pageable pageable) {
        int start = (int) pageable.getOffset();
        if (start >= all.size()) {
            return new PageImpl<>(List.of(), pageable, all.size());
        }
        int end = Math.min(start + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(start, end), pageable, all.size());
    }
}
