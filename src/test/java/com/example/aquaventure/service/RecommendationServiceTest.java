package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.surfer.RecommendationDto;
import com.example.aquaventure.entity.*;
import com.example.aquaventure.repository.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RecommendationServiceTest {

    @Autowired
    private RecommendationService recommendationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private SurferProfileRepository surferProfileRepository;
    @Autowired
    private SurfLocationRepository surfLocationRepository;
    @Autowired
    private SurfSchoolRepository surfSchoolRepository;
    @Autowired
    private LessonRepository lessonRepository;
    @Autowired
    private InstructorRepository instructorRepository;
    @Autowired
    private LessonSlotRepository lessonSlotRepository;

    private SurfLocation arugamBay;
    private SurfLocation weligama;
    private SurfLocation closedSpot;
    private SurfSchool approvedSchool;
    private SurfSchool pendingSchool;

    @BeforeEach
    void setUp() {
        arugamBay = surfLocationRepository.save(location("Arugam Bay Rec", true));
        weligama = surfLocationRepository.save(location("Weligama Rec", true));
        closedSpot = surfLocationRepository.save(location("Closed Rec", false));

        approvedSchool = school("rec-approved@example.com", SchoolStatus.APPROVED);
        pendingSchool = school("rec-pending@example.com", SchoolStatus.PENDING);

        lesson(approvedSchool, "Beginner Private AB", SkillLevel.BEGINNER, LessonType.PRIVATE, 9000, arugamBay, true, true);
        lesson(approvedSchool, "All Levels Group W", SkillLevel.ALL_LEVELS, LessonType.GROUP, 5000, weligama, true, true);
        lesson(approvedSchool, "Advanced Coaching AB", SkillLevel.ADVANCED, LessonType.PRIVATE, 12000, arugamBay, true, true);
        lesson(approvedSchool, "Inactive Beginner", SkillLevel.BEGINNER, LessonType.GROUP, 5000, arugamBay, false, true);
        lesson(approvedSchool, "No Slots Beginner", SkillLevel.BEGINNER, LessonType.GROUP, 5000, arugamBay, true, false);
        lesson(approvedSchool, "Closed Spot Beginner", SkillLevel.BEGINNER, LessonType.GROUP, 5000, closedSpot, true, true);
        lesson(pendingSchool, "Pending School Beginner", SkillLevel.BEGINNER, LessonType.GROUP, 5000, arugamBay, true, true);
    }

    private SurfLocation location(String name, boolean active) {
        SurfLocation loc = new SurfLocation();
        loc.setName(name);
        loc.setLatitude(1.0);
        loc.setLongitude(1.0);
        loc.setActive(active);
        return loc;
    }

    private SurfSchool school(String email, SchoolStatus status) {
        User owner = new User();
        owner.setFirstname("Owner");
        owner.setLastname("Test");
        owner.setEmail(email);
        owner.setPassword("Hashed1!");
        owner.setRole(Role.SCHOOL_ADMIN);
        owner = userRepository.save(owner);

        SurfSchool school = new SurfSchool();
        school.setOwner(owner);
        school.setName("School " + email);
        school.setBusinessRegistrationNumber("BRN-" + email);
        school.setStatus(status);
        return surfSchoolRepository.save(school);
    }

    private void lesson(SurfSchool school, String title, SkillLevel level, LessonType type, int price,
                        SurfLocation location, boolean active, boolean withFutureSlot) {
        Lesson lesson = new Lesson();
        lesson.setSchool(school);
        lesson.setTitle(title);
        lesson.setLessonType(type);
        lesson.setSkillLevel(level);
        lesson.setDurationMinutes(90);
        lesson.setPrice(BigDecimal.valueOf(price));
        lesson.setCurrency(Currency.LKR);
        lesson.setMaxParticipants(6);
        lesson.setLocation(location);
        lesson.setActive(active);
        lesson = lessonRepository.save(lesson);
        if (withFutureSlot) {
            Instructor instructor = new Instructor();
            instructor.setSchool(school);
            instructor.setName("Coach " + title);
            instructor.setSkillLevelsTaught(new java.util.HashSet<>(java.util.List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED)));
            instructor = instructorRepository.save(instructor);
            LessonSlot slot = new LessonSlot();
            slot.setLesson(lesson);
            slot.setInstructor(instructor);
            slot.setStartTime(Instant.now().plus(3, ChronoUnit.DAYS));
            slot.setEndTime(Instant.now().plus(3, ChronoUnit.DAYS).plus(90, ChronoUnit.MINUTES));
            slot.setCapacity(6);
            lessonSlotRepository.save(slot);
        }
    }

    private Long surfer(SkillLevel level, SurfLocation preferred, LessonType type, Integer min, Integer max) {
        User surfer = new User();
        surfer.setFirstname("Surfer");
        surfer.setLastname("Test");
        surfer.setEmail("surfer-rec-" + System.nanoTime() + "@example.com");
        surfer.setPassword("Hashed1!");
        surfer.setRole(Role.SURFER);
        surfer = userRepository.save(surfer);

        SurferProfile profile = new SurferProfile();
        profile.setUser(surfer);
        profile.setSkillLevel(level);
        profile.setPreferredLocation(preferred);
        profile.setPreferredLessonType(type);
        profile.setBudgetMin(min == null ? null : BigDecimal.valueOf(min));
        profile.setBudgetMax(max == null ? null : BigDecimal.valueOf(max));
        surferProfileRepository.save(profile);
        return surfer.getId();
    }

    @SuppressWarnings("unchecked")
    private List<RecommendationDto> items(Map<String, Object> result) {
        return (List<RecommendationDto>) result.get("items");
    }

    @Test
    void onlyBookableLessonsAreRecommended() {
        Long surferId = surfer(SkillLevel.BEGINNER, arugamBay, LessonType.PRIVATE, 5000, 10000);

        List<String> titles = items(recommendationService.recommend(surferId, RecommendationService.Overrides.none(), 10))
                .stream().map(RecommendationDto::getTitle).toList();

        assertThat(titles).containsExactly("Beginner Private AB", "All Levels Group W");
        assertThat(titles).doesNotContain("Inactive Beginner", "No Slots Beginner", "Closed Spot Beginner",
                "Pending School Beginner", "Advanced Coaching AB");
    }

    @Test
    void exactMatchScoresHighestAndExplainsWhy() {
        Long surferId = surfer(SkillLevel.BEGINNER, arugamBay, LessonType.PRIVATE, 5000, 10000);

        RecommendationDto top = items(recommendationService.recommend(surferId, RecommendationService.Overrides.none(), 10)).get(0);

        assertThat(top.getTitle()).isEqualTo("Beginner Private AB");
        assertThat(top.getMatchScore()).isGreaterThanOrEqualTo(90);
        assertThat(top.getReasons()).contains("Matches your Beginner level", "At your preferred spot: Arugam Bay Rec",
                "Private lesson, as you prefer", "Within your budget (LKR 5,000–10,000)");
    }

    @Test
    @SuppressWarnings("unchecked")
    void eachRecommendationListsSuitableInstructorsAndTheirSlots() {
        Long surferId = surfer(SkillLevel.BEGINNER, arugamBay, LessonType.PRIVATE, 5000, 10000);

        RecommendationDto top = items(recommendationService.recommend(surferId, RecommendationService.Overrides.none(), 10)).get(0);

        assertThat(top.getSuitableInstructors()).hasSize(1);
        assertThat(top.getSuitableInstructors().get(0).get("name")).isEqualTo("Coach Beginner Private AB");
        assertThat((List<Object>) top.getSuitableInstructors().get(0).get("reasons")).contains("Teaches Beginner surfers");
        assertThat(top.getSlots()).hasSize(1);
        assertThat(top.getSlots().get(0).get("spotsLeft")).isEqualTo(6);
    }

    @Test
    void queryOverridesReplaceSavedPreferences() {
        Long surferId = surfer(SkillLevel.BEGINNER, arugamBay, LessonType.PRIVATE, 5000, 10000);

        List<RecommendationDto> result = items(recommendationService.recommend(surferId,
                new RecommendationService.Overrides(SkillLevel.ADVANCED, null, null, null, BigDecimal.valueOf(15000)), 10));

        assertThat(result).extracting(RecommendationDto::getTitle).containsExactly("Advanced Coaching AB", "All Levels Group W");
    }

    @Test
    void incompleteProfileIsFlaggedAndGetsPopularLessons() {
        Long surferId = surfer(SkillLevel.BEGINNER, null, null, null, null);

        Map<String, Object> result = recommendationService.recommend(surferId, RecommendationService.Overrides.none(), 10);

        assertThat(result.get("profileIncomplete")).isEqualTo(true);
        assertThat(items(result)).isNotEmpty();
    }

    @Test
    void noProfile_isIncomplete() {
        User surfer = new User();
        surfer.setFirstname("No");
        surfer.setLastname("Profile");
        surfer.setEmail("no-profile-rec@example.com");
        surfer.setPassword("Hashed1!");
        surfer.setRole(Role.SURFER);
        surfer = userRepository.save(surfer);

        assertThat(recommendationService.recommend(surfer.getId(), RecommendationService.Overrides.none(), 6)
                .get("profileIncomplete")).isEqualTo(true);
    }
}
