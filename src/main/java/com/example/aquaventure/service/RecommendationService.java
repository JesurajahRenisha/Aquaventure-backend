package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.surfer.RecommendationDto;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurferProfile;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfLocationRepository;
import com.example.aquaventure.repository.SurferProfileRepository;
import com.example.aquaventure.repository.spec.LessonSpecifications;
import com.example.aquaventure.repository.spec.Specs;

/**
 * Personalised lesson recommendations. Every bookable lesson (ACTIVE lesson, APPROVED school,
 * ACTIVE location, at least one future slot with room) is scored by {@link RecommendationScorer}.
 */
@Service
public class RecommendationService {

    public static final int DEFAULT_LIMIT = 6;

    private final SurferProfileRepository surferProfileRepository;
    private final LessonRepository lessonRepository;
    private LessonSlotRepository lessonSlotRepository;
    private ReviewRepository reviewRepository;
    private BookingRepository bookingRepository;
    private SurfLocationRepository surfLocationRepository;

    public RecommendationService(SurferProfileRepository surferProfileRepository, LessonRepository lessonRepository) {
        this.surferProfileRepository = surferProfileRepository;
        this.lessonRepository = lessonRepository;
    }

    @Autowired(required = false)
    public void setCollaborators(LessonSlotRepository lessonSlotRepository, ReviewRepository reviewRepository,
                                 BookingRepository bookingRepository, SurfLocationRepository surfLocationRepository) {
        this.lessonSlotRepository = lessonSlotRepository;
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
        this.surfLocationRepository = surfLocationRepository;
    }

    /** Query-string overrides for "try other preferences"; null fields fall back to the saved profile. */
    public record Overrides(SkillLevel skillLevel, Long locationId, LessonType lessonType, BigDecimal budgetMin,
                            BigDecimal budgetMax) {
        public static Overrides none() {
            return new Overrides(null, null, null, null, null);
        }
    }

    /** Legacy list form (no overrides, default limit). */
    @Transactional(readOnly = true)
    public List<RecommendationDto> recommendFor(Long userId) {
        @SuppressWarnings("unchecked")
        List<RecommendationDto> items = (List<RecommendationDto>) recommend(userId, Overrides.none(), DEFAULT_LIMIT).get("items");
        return items;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> recommend(Long userId, Overrides o, int limit) {
        SurferProfile profile = surferProfileRepository.findByUserId(userId).orElse(null);
        SkillLevel skill = o.skillLevel() != null ? o.skillLevel() : profile != null ? profile.getSkillLevel() : null;
        Long locationId = o.locationId() != null ? o.locationId()
                : profile != null && profile.getPreferredLocation() != null ? profile.getPreferredLocation().getId() : null;
        LessonType type = o.lessonType() != null ? o.lessonType() : profile != null ? profile.getPreferredLessonType() : null;
        BigDecimal min = o.budgetMin() != null ? o.budgetMin() : profile != null ? profile.getBudgetMin() : null;
        BigDecimal max = o.budgetMax() != null ? o.budgetMax() : profile != null ? profile.getBudgetMax() : null;
        String locationName = null;
        if (locationId != null && surfLocationRepository != null) {
            SurfLocation location = surfLocationRepository.findById(locationId).orElse(null);
            if (location != null && !location.isActive()) {
                locationId = null; // a deactivated spot is not a usable preference
            } else if (location != null) {
                locationName = location.getName();
            }
        }
        boolean incomplete = profile == null || (locationId == null && type == null && max == null);

        RecommendationScorer.Preferences prefs =
                new RecommendationScorer.Preferences(skill, locationId, locationName, type, min, max);
        Map<Long, Double> ratings = schoolRatings();
        List<RecommendationDto> scored = new ArrayList<>();
        for (Lesson lesson : bookableLessons()) {
            List<LessonSlot> slots = futureOpenSlots(lesson.getId());
            if (lessonSlotRepository != null && slots.isEmpty()) {
                continue;
            }
            Double rating = ratings.get(lesson.getSchool().getId());
            RecommendationScorer.Result result = RecommendationScorer.score(new RecommendationScorer.Candidate(
                    lesson.getSkillLevel(), lesson.getLocation() != null ? lesson.getLocation().getId() : null,
                    lesson.getLocation() != null ? lesson.getLocation().getName() : null, lesson.getLessonType(),
                    lesson.getPrice(), rating), prefs);
            if (result.excluded()) {
                continue;
            }
            List<InstructorMatcher.Match> instructors = InstructorMatcher.suitable(skill, lesson, slots);
            if (lessonSlotRepository != null && instructors.isEmpty()) {
                continue; // nobody available who teaches this surfer's level
            }
            scored.add(toDto(lesson, instructors, rating, result.score(), result.reasons()));
        }
        scored.sort(Comparator.comparingInt(RecommendationDto::getMatchScore).reversed()
                .thenComparing(RecommendationDto::getPrice));

        List<RecommendationDto> items = scored.stream().limit(limit).toList();
        if (incomplete) {
            items = popular(limit, ratings, skill);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("profileIncomplete", incomplete);
        result.put("preferences", Summary.of("skillLevel", skill, "locationId", locationId, "locationName", locationName,
                "lessonType", type, "budgetMin", min, "budgetMax", max));
        result.put("items", items);
        result.put("totalMatches", scored.size());
        return result;
    }

    /** Most-booked bookable lessons, used when the surfer hasn't filled in their preferences yet. */
    private List<RecommendationDto> popular(int limit, Map<Long, Double> ratings, SkillLevel skill) {
        List<RecommendationDto> result = new ArrayList<>();
        for (Lesson lesson : bookableLessons()) {
            List<LessonSlot> slots = futureOpenSlots(lesson.getId());
            if (lessonSlotRepository != null && slots.isEmpty()) {
                continue;
            }
            List<InstructorMatcher.Match> instructors = InstructorMatcher.suitable(skill, lesson, slots);
            if (lessonSlotRepository != null && instructors.isEmpty()) {
                continue;
            }
            long bookings = bookingRepository == null ? 0
                    : bookingRepository.count(Specs.eq("lessonSlot.lesson.id", lesson.getId()));
            RecommendationDto dto = toDto(lesson, instructors, ratings.get(lesson.getSchool().getId()),
                    (int) Math.min(100, 50 + bookings), List.of("Popular with other surfers (" + bookings + " bookings)"));
            dto.setMatchReason("Popular lesson");
            result.add(dto);
        }
        result.sort(Comparator.comparingInt(RecommendationDto::getMatchScore).reversed());
        return result.stream().limit(limit).toList();
    }

    private List<Lesson> bookableLessons() {
        Specification<Lesson> spec = Specification.<Lesson>where(LessonSpecifications.isActiveAtApprovedSchool())
                .and(LessonSpecifications.atActiveLocation());
        return lessonRepository.findAll(spec);
    }

    private List<LessonSlot> futureOpenSlots(Long lessonId) {
        if (lessonSlotRepository == null) {
            return List.of();
        }
        return lessonSlotRepository.findFutureOpenForLesson(lessonId, Instant.now()).stream()
                .filter(s -> s.getBookedCount() < s.getCapacity()).toList();
    }

    private Map<Long, Double> schoolRatings() {
        Map<Long, Double> ratings = new HashMap<>();
        if (reviewRepository != null) {
            for (Object[] row : reviewRepository.averagesBySchool()) {
                ratings.put((Long) row[0], Math.round(((Number) row[1]).doubleValue() * 10) / 10.0);
            }
        }
        return ratings;
    }

    private RecommendationDto toDto(Lesson lesson, List<InstructorMatcher.Match> instructors, Double rating, int score,
                                    List<String> reasons) {
        List<LessonSlot> slots = instructors.stream().flatMap(m -> m.slots().stream())
                .sorted(Comparator.comparing(LessonSlot::getStartTime)).toList();
        RecommendationDto dto = new RecommendationDto();
        dto.setLessonId(lesson.getId());
        dto.setTitle(lesson.getTitle());
        dto.setDescription(lesson.getDescription());
        dto.setSchoolId(lesson.getSchool().getId());
        dto.setSchoolName(lesson.getSchool().getName());
        dto.setSchoolLogoUrl(lesson.getSchool().getLogoUrl());
        dto.setLocationName(lesson.getLocation() != null ? lesson.getLocation().getName() : null);
        dto.setLocationId(lesson.getLocation() != null ? lesson.getLocation().getId() : null);
        dto.setRegion(lesson.getLocation() != null ? lesson.getLocation().getRegion() : null);
        dto.setSkillLevel(lesson.getSkillLevel());
        dto.setLessonType(lesson.getLessonType());
        dto.setPrice(lesson.getPrice());
        dto.setCurrency(lesson.getCurrency());
        dto.setDurationMinutes(lesson.getDurationMinutes());
        dto.setMaxParticipants(lesson.getMaxParticipants());
        dto.setImageUrl(lesson.getImageUrl());
        dto.setSchoolRating(rating);
        dto.setMatchScore(score);
        dto.setReasons(reasons);
        dto.setMatchReason(reasons.isEmpty() ? "A good fit for you" : reasons.get(0));
        dto.setAvailableSlots(slots.size());
        dto.setNextSlotStart(slots.isEmpty() ? null : slots.get(0).getStartTime());
        dto.setSuitableInstructors(instructors.stream().map(m -> {
            var ins = m.instructor();
            return Summary.of("id", ins.getId(), "name", ins.getName(), "photoUrl", ins.getPhotoUrl(),
                    "experienceYears", ins.getExperienceYears(),
                    "skillLevels", ins.getSkillLevelsTaught().stream().sorted().toList(),
                    "languages", new ArrayList<>(ins.getLanguages()), "reasons", m.reasons(), "openSlots", m.slots().size());
        }).toList());
        dto.setSlots(slots.stream().map(sl -> Summary.of("id", sl.getId(), "startTime", sl.getStartTime(), "endTime", sl.getEndTime(),
                "instructorId", sl.getInstructor().getId(), "instructorName", sl.getInstructor().getName(),
                "spotsLeft", sl.getCapacity() - sl.getBookedCount())).toList());
        return dto;
    }
}
