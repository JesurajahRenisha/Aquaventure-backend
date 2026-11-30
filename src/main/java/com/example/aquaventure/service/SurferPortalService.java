package com.example.aquaventure.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.SurferProfile;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfLocationRepository;
import com.example.aquaventure.repository.SurferProfileRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

/** Surfer dashboard, surf spot explorer and surf conditions. */
@Service
public class SurferPortalService {

    private static final List<Map<String, String>> QUOTES = List.of(
            Map.of("text", "The best surfer out there is the one having the most fun.", "author", "Duke Kahanamoku"),
            Map.of("text", "You can't stop the waves, but you can learn to surf.", "author", "Jon Kabat-Zinn"),
            Map.of("text", "Surfing is the most blissful experience you can have on this planet.", "author", "John McCarthy"),
            Map.of("text", "Paddle out. Turn around. Raise your arms. Go.", "author", "Surf proverb"),
            Map.of("text", "Every wave is a lesson. Every wipeout is progress.", "author", "AquaVenture"));

    private final UserRepository userRepository;
    private final SurferProfileRepository surferProfileRepository;
    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private final ProgressTrackerService progressTrackerService;
    private final SurfLocationRepository surfLocationRepository;
    private final SurfLocationService surfLocationService;
    private final SurfConditionService surfConditionService;
    private final LessonRepository lessonRepository;
    private final ReviewRepository reviewRepository;

    public SurferPortalService(UserRepository userRepository, SurferProfileRepository surferProfileRepository,
                               BookingRepository bookingRepository, BookingService bookingService,
                               ProgressTrackerService progressTrackerService, SurfLocationRepository surfLocationRepository,
                               SurfLocationService surfLocationService, SurfConditionService surfConditionService,
                               LessonRepository lessonRepository, ReviewRepository reviewRepository) {
        this.userRepository = userRepository;
        this.surferProfileRepository = surferProfileRepository;
        this.bookingRepository = bookingRepository;
        this.bookingService = bookingService;
        this.progressTrackerService = progressTrackerService;
        this.surfLocationRepository = surfLocationRepository;
        this.surfLocationService = surfLocationService;
        this.surfConditionService = surfConditionService;
        this.lessonRepository = lessonRepository;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(Long surferId) {
        User user = userRepository.findById(surferId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + surferId));
        SurferProfile profile = surferProfileRepository.findByUserId(surferId).orElse(null);
        List<Booking> completed = bookingRepository.findBySurferIdAndStatus(surferId, BookingStatus.COMPLETED);
        int minutes = completed.stream().mapToInt(b -> b.getLessonSlot().getLesson().getDurationMinutes()).sum();
        Instant now = Instant.now();
        var next = bookingRepository.findAll(Specs.<Booking>eq("surfer.id", surferId)
                        .and((root, query, cb) -> cb.and(
                                root.get("status").in(BookingStatus.ACCEPTED, BookingStatus.PENDING),
                                cb.greaterThan(root.get("lessonSlot").get("startTime"), now))),
                PageRequest.of(0, 1, Sort.by("lessonSlot.startTime"))).getContent();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("firstName", user.getFirstname());
        result.put("profilePictureUrl", user.getProfilePictureUrl());
        result.put("skillLevel", profile != null ? profile.getSkillLevel() : SkillLevel.BEGINNER);
        result.put("totalBookings", bookingRepository.countBySurferId(surferId));
        result.put("completedLessons", completed.size());
        result.put("totalSurfHours", Math.round(minutes / 6.0) / 10.0);
        result.put("nextUpcomingLesson", next.isEmpty() ? null : bookingService.getForSurfer(surferId, next.get(0).getId()));
        result.put("progress", progressTrackerService.snapshot(surferId));
        result.put("achievements", progressTrackerService.achievements(surferId));
        result.put("profileCompleteness", profile == null ? 0
                : com.example.aquaventure.mapper.SurferProfileMapper.completeness(profile));
        result.put("quote", QUOTES.get(LocalDate.now(Specs.ZONE).getDayOfYear() % QUOTES.size()));
        return result;
    }

    // ------------------------------------------------------------------ spots

    /** sort: name (default) | wave_desc | wave_asc. rating: Poor/Fair/Good/Excellent. */
    @Transactional
    public List<Map<String, Object>> spots(String q, String region, SkillLevel skillLevel, String rating, String sort) {
        Map<Long, Integer> schoolCounts = new HashMap<>();
        List<Map<String, Object>> result = surfLocationRepository.findByActiveTrue().stream()
                .filter(l -> q == null || q.isBlank() || l.getName().toLowerCase().contains(q.toLowerCase())
                        || (l.getArea() != null && l.getArea().toLowerCase().contains(q.toLowerCase())))
                .filter(l -> region == null || region.isBlank() || region.equalsIgnoreCase(l.getRegion()))
                .filter(l -> skillLevel == null || l.getSkillLevels().contains(skillLevel))
                .map(l -> {
                    SurfConditionService.Forecast f = surfConditionService.forecast(l, false);
                    Map<String, Object> m = spotBase(l, schoolCounts);
                    m.put("current", f.today() == null ? null : SurfConditionService.toMap(f.today()));
                    m.put("conditionsSource", f.source());
                    return m;
                })
                .filter(m -> rating == null || rating.isBlank() || (m.get("current") != null
                        && rating.equalsIgnoreCase((String) ((Map<?, ?>) m.get("current")).get("rating"))))
                .sorted(spotComparator(sort))
                .toList();
        return result;
    }

    private static Comparator<Map<String, Object>> spotComparator(String sort) {
        Comparator<Map<String, Object>> byName = Comparator.comparing(m -> ((String) m.get("name")));
        Comparator<Map<String, Object>> byWave = Comparator.comparing(m -> {
            Map<?, ?> c = (Map<?, ?>) m.get("current");
            return c == null || c.get("waveHeightM") == null ? 0.0 : (Double) c.get("waveHeightM");
        });
        return switch (sort == null ? "name" : sort) {
            case "wave_desc", "wave" -> byWave.reversed().thenComparing(byName);
            case "wave_asc" -> byWave.thenComparing(byName);
            default -> byName;
        };
    }

    @Transactional
    public Map<String, Object> spot(Long id, SkillLevel level) {
        SurfLocation location = surfLocationService.getByIdOrThrow(id);
        if (!location.isActive()) {
            throw new ResourceNotFoundException("Surf spot not found: " + id);
        }
        Map<String, Object> m = spotBase(location, new HashMap<>());
        Map<String, Object> conditions = surfConditionService.conditionsFor(location, level);
        m.put("conditions", conditions);
        m.put("current", conditions.get("current"));
        m.put("schools", schoolsAt(location));
        return m;
    }

    @Transactional
    public Map<String, Object> conditions(Long surferId, Long locationId) {
        SurferProfile profile = surferProfileRepository.findByUserId(surferId).orElse(null);
        SurfLocation location;
        if (locationId != null) {
            location = surfLocationService.getByIdOrThrow(locationId);
        } else if (profile != null && profile.getPreferredLocation() != null && profile.getPreferredLocation().isActive()) {
            location = profile.getPreferredLocation();
        } else {
            location = surfLocationRepository.findByActiveTrue().stream().min(Comparator.comparing(SurfLocation::getId))
                    .orElseThrow(() -> new ResourceNotFoundException("No surf locations available"));
        }
        if (!location.isActive()) {
            throw new ResourceNotFoundException("Surf spot not found: " + location.getId());
        }
        Map<String, Object> result = surfConditionService.conditionsFor(location,
                profile != null ? profile.getSkillLevel() : SkillLevel.BEGINNER);
        result.put("skillLevel", profile != null ? profile.getSkillLevel() : SkillLevel.BEGINNER);
        return result;
    }

    private Map<String, Object> spotBase(SurfLocation l, Map<Long, Integer> schoolCounts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.getId());
        m.put("name", l.getName());
        m.put("area", l.getArea());
        m.put("region", l.getRegion());
        m.put("description", l.getDescription());
        m.put("imageUrl", l.getImageUrl());
        m.put("latitude", l.getLatitude());
        m.put("longitude", l.getLongitude());
        m.put("waveType", l.getWaveType());
        m.put("bestSeason", l.getBestSeason());
        m.put("skillLevels", l.getSkillLevels().stream().sorted().toList());
        m.put("schoolCount", schoolCounts.computeIfAbsent(l.getId(), id -> surfLocationService.schoolsAt(id).size()));
        return m;
    }

    private List<Map<String, Object>> schoolsAt(SurfLocation location) {
        return surfLocationService.schoolsAt(location.getId()).stream()
                .sorted(Comparator.comparing(SurfSchool::getName))
                .map(s -> {
                    List<Lesson> lessons = lessonRepository.findBySchoolIdAndActiveTrue(s.getId());
                    Double avg = reviewRepository.averageForSchool(s.getId());
                    return Summary.of("id", s.getId(), "name", s.getName(), "logoUrl", s.getLogoUrl(),
                            "coverImageUrl", s.getCoverImageUrl(),
                            "rating", avg == null ? null : Math.round(avg * 10) / 10.0,
                            "reviewCount", reviewRepository.countForSchool(s.getId()),
                            "minPrice", lessons.stream().map(Lesson::getPrice).min(java.math.BigDecimal::compareTo).orElse(null),
                            "lessonCount", lessons.size());
                }).toList();
    }
}
