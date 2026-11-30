package com.example.aquaventure.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Achievement;
import com.example.aquaventure.entity.AchievementCode;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SkillProgress;
import com.example.aquaventure.entity.SurferAchievement;
import com.example.aquaventure.entity.SurferProfile;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.repository.AchievementRepository;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SkillProgressRepository;
import com.example.aquaventure.repository.SurferAchievementRepository;
import com.example.aquaventure.repository.SurferProfileRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

/**
 * Skill progress, levels and achievements.
 * <p>Each completed lesson moves the surfer toward the next level. The thresholds are cumulative
 * completed-lesson counts from config: by default Beginner → Intermediate after 10 lessons and
 * Intermediate → Advanced after 25 (so 15 more). Reaching 100% moves the surfer up a level.</p>
 */
@Service
public class ProgressTrackerService {

    private final SkillProgressRepository skillProgressRepository;
    private final SurferProfileRepository surferProfileRepository;
    private final BookingRepository bookingRepository;
    private final AchievementRepository achievementRepository;
    private final SurferAchievementRepository surferAchievementRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;
    private final int toIntermediate;
    private final int toAdvanced;

    public ProgressTrackerService(SkillProgressRepository skillProgressRepository,
                                  SurferProfileRepository surferProfileRepository, BookingRepository bookingRepository,
                                  AchievementRepository achievementRepository,
                                  SurferAchievementRepository surferAchievementRepository,
                                  ReviewRepository reviewRepository, UserRepository userRepository,
                                  ActivityLogService activityLogService,
                                  @Value("${app.progress.beginner-to-intermediate-lessons:10}") int toIntermediate,
                                  @Value("${app.progress.intermediate-to-advanced-lessons:25}") int toAdvanced) {
        this.skillProgressRepository = skillProgressRepository;
        this.surferProfileRepository = surferProfileRepository;
        this.bookingRepository = bookingRepository;
        this.achievementRepository = achievementRepository;
        this.surferAchievementRepository = surferAchievementRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.activityLogService = activityLogService;
        this.toIntermediate = toIntermediate;
        this.toAdvanced = toAdvanced;
    }

    /** Progress gained per completed lesson at the given level (percentage points). */
    public int stepFor(SkillLevel level) {
        int lessons = switch (level) {
            case BEGINNER -> toIntermediate;
            case INTERMEDIATE -> toAdvanced - toIntermediate;
            default -> toAdvanced;
        };
        return Math.max(1, (int) Math.round(100.0 / Math.max(1, lessons)));
    }

    public static SkillLevel nextLevel(SkillLevel level) {
        return switch (level) {
            case BEGINNER -> SkillLevel.INTERMEDIATE;
            case INTERMEDIATE -> SkillLevel.ADVANCED;
            default -> null;
        };
    }

    // ------------------------------------------------------------------ events

    /** Called whenever a booking becomes COMPLETED. */
    @Transactional
    public void onLessonCompleted(Booking booking) {
        User surfer = booking.getSurfer();
        SurferProfile profile = surferProfileRepository.findByUserId(surfer.getId()).orElse(null);
        SkillLevel level = profile != null ? profile.getSkillLevel() : SkillLevel.BEGINNER;
        int current = currentPercent(surfer.getId(), level);
        int next = current + stepFor(level);
        String title = booking.getLessonSlot().getLesson().getTitle();
        if (next >= 100 && nextLevel(level) != null && profile != null) {
            SkillLevel newLevel = nextLevel(level);
            record(surfer, level, 100, "Completed " + title);
            profile.setSkillLevel(newLevel);
            surferProfileRepository.save(profile);
            record(surfer, newLevel, 0, "Moved up to " + pretty(newLevel));
            activityLogService.log(ActivityType.SKILL_LEVEL_CHANGED, "You moved up to " + pretty(newLevel) + "!",
                    surfer, null, surfer, "SURFER", surfer.getId());
        } else {
            record(surfer, level, Math.min(100, next), "Completed " + title);
        }
        activityLogService.log(ActivityType.BOOKING_COMPLETED, "Completed \"" + title + "\" with "
                        + booking.getSchool().getName(), booking.getSchool().getOwner(), null, surfer, "BOOKING",
                booking.getId());
        evaluateAchievements(surfer.getId());
    }

    /** Called when the surfer edits their skill level on the profile. */
    @Transactional
    public void onSkillLevelChanged(User surfer, SkillLevel oldLevel, SkillLevel newLevel) {
        if (oldLevel == newLevel) {
            return;
        }
        record(surfer, newLevel, 0, "Skill level set to " + pretty(newLevel));
        activityLogService.log(ActivityType.SKILL_LEVEL_CHANGED, "Skill level changed to " + pretty(newLevel),
                surfer, null, surfer, "SURFER", surfer.getId());
        evaluateAchievements(surfer.getId());
    }

    private void record(User surfer, SkillLevel level, int percent, String note) {
        SkillProgress row = new SkillProgress();
        row.setSurfer(surfer);
        row.setSkillLevel(level);
        row.setProgressPercent(percent);
        row.setRecordedAt(Instant.now());
        row.setNote(note);
        skillProgressRepository.save(row);
    }

    // ------------------------------------------------------------------ achievements

    /** Awards any achievement the surfer qualifies for and doesn't have yet. Returns the newly awarded codes. */
    @Transactional
    public List<AchievementCode> evaluateAchievements(Long surferId) {
        List<Instant> lessonTimes = completedLessonTimes(surferId);
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(lessonTimes, leveledUpAt(surferId));
        List<AchievementCode> awarded = new ArrayList<>();
        User surfer = null;
        for (Map.Entry<AchievementCode, Instant> e : earned.entrySet()) {
            if (surferAchievementRepository.existsBySurferIdAndAchievementCode(surferId, e.getKey())) {
                continue;
            }
            Achievement achievement = achievementRepository.findByCode(e.getKey()).orElse(null);
            if (achievement == null) {
                continue;
            }
            if (surfer == null) {
                surfer = userRepository.getReferenceById(surferId);
            }
            SurferAchievement sa = new SurferAchievement();
            sa.setSurfer(surfer);
            sa.setAchievement(achievement);
            sa.setEarnedAt(e.getValue());
            surferAchievementRepository.save(sa);
            activityLogService.log(ActivityType.ACHIEVEMENT_EARNED, "Achievement unlocked: " + achievement.getTitle(),
                    surfer, null, surfer, "ACHIEVEMENT", achievement.getId());
            awarded.add(e.getKey());
        }
        return awarded;
    }

    /** First time the surfer's recorded level was higher than an earlier recorded level. */
    private Instant leveledUpAt(Long surferId) {
        SkillLevel max = null;
        for (SkillProgress p : skillProgressRepository.findBySurferIdOrderByRecordedAtAsc(surferId)) {
            if (max != null && p.getSkillLevel().ordinal() > max.ordinal() && p.getSkillLevel() != SkillLevel.ALL_LEVELS) {
                return p.getRecordedAt();
            }
            if (max == null || p.getSkillLevel().ordinal() > max.ordinal()) {
                max = p.getSkillLevel();
            }
        }
        return null;
    }

    private List<Instant> completedLessonTimes(Long surferId) {
        return bookingRepository.findBySurferIdAndStatus(surferId, BookingStatus.COMPLETED).stream()
                .map(b -> b.getLessonSlot().getStartTime()).sorted().toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> achievements(Long surferId) {
        Map<AchievementCode, SurferAchievement> mine = new LinkedHashMap<>();
        for (SurferAchievement sa : surferAchievementRepository.findBySurferId(surferId)) {
            mine.put(sa.getAchievement().getCode(), sa);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Achievement a : achievementRepository.findAll(org.springframework.data.domain.Sort.by("id"))) {
            SurferAchievement sa = mine.get(a.getCode());
            result.add(Summary.of("code", a.getCode(), "title", a.getTitle(), "description", a.getDescription(),
                    "icon", a.getIcon(), "earned", sa != null, "earnedAt", sa != null ? sa.getEarnedAt() : null));
        }
        return result;
    }

    // ------------------------------------------------------------------ views

    private int currentPercent(Long surferId, SkillLevel level) {
        return skillProgressRepository.findFirstBySurferIdOrderByRecordedAtDesc(surferId)
                .filter(p -> p.getSkillLevel() == level)
                .map(SkillProgress::getProgressPercent).orElse(0);
    }

    /** Absolute score across levels (Beginner 0–100, Intermediate 100–200, Advanced 200–300). */
    private static int absolute(SkillLevel level, int percent) {
        return Math.min(2, level.ordinal()) * 100 + percent;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> snapshot(Long surferId) {
        SkillLevel level = surferProfileRepository.findByUserId(surferId).map(SurferProfile::getSkillLevel)
                .orElse(SkillLevel.BEGINNER);
        int percent = currentPercent(surferId, level);
        Instant monthStart = LocalDate.now(Specs.ZONE).withDayOfMonth(1).atStartOfDay(Specs.ZONE).toInstant();
        int before = skillProgressRepository.findFirstBySurferIdAndRecordedAtBeforeOrderByRecordedAtDesc(surferId, monthStart)
                .map(p -> absolute(p.getSkillLevel(), p.getProgressPercent())).orElse(absolute(level, 0));
        SkillLevel next = nextLevel(level);
        int lessonsDone = completedLessonTimes(surferId).size();
        return Summary.of("skillLevel", level, "progressPercent", percent, "nextLevel", next,
                "changeThisMonth", Math.max(0, absolute(level, percent) - before),
                "completedLessons", lessonsDone,
                "lessonsToNextLevel", next == null ? 0 : (int) Math.ceil((100 - percent) / (double) stepFor(level)));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> tracker(Long surferId, String range) {
        Instant from = switch (range == null ? "6m" : range) {
            case "1y" -> Instant.now().minus(365, ChronoUnit.DAYS);
            case "all" -> Instant.EPOCH;
            default -> Instant.now().minus(183, ChronoUnit.DAYS);
        };
        List<Booking> completed = bookingRepository.findBySurferIdAndStatus(surferId, BookingStatus.COMPLETED);
        List<Booking> inRange = completed.stream().filter(b -> b.getLessonSlot().getStartTime().isAfter(from)).toList();
        int minutes = completed.stream().mapToInt(b -> b.getLessonSlot().getLesson().getDurationMinutes()).sum();

        List<SkillProgress> history = skillProgressRepository.findBySurferIdOrderByRecordedAtAsc(surferId);
        List<Map<String, Object>> series = new ArrayList<>();
        Integer startScore = null;
        for (SkillProgress p : history) {
            if (p.getRecordedAt().isBefore(from)) {
                startScore = absolute(p.getSkillLevel(), p.getProgressPercent());
                continue;
            }
            if (startScore == null) {
                startScore = absolute(p.getSkillLevel(), p.getProgressPercent());
            }
            series.add(Summary.of("date", p.getRecordedAt(), "skillLevel", p.getSkillLevel(),
                    "progressPercent", p.getProgressPercent(), "score", absolute(p.getSkillLevel(), p.getProgressPercent()),
                    "note", p.getNote()));
        }
        Map<String, Object> snap = snapshot(surferId);
        int endScore = absolute((SkillLevel) snap.get("skillLevel"), (Integer) snap.get("progressPercent"));
        Double avgRating = reviewRepository.averageForSurfer(surferId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("range", range == null ? "6m" : range);
        result.put("totalCompletedLessons", completed.size());
        result.put("completedLessonsInRange", inRange.size());
        result.put("skillImprovement", startScore == null ? 0 : Math.max(0, endScore - startScore));
        result.put("totalSurfHours", Math.round(minutes / 6.0) / 10.0);
        result.put("averageLessonRating", avgRating == null ? null : Math.round(avgRating * 10) / 10.0);
        result.put("current", snap);
        result.put("series", series);
        result.put("achievements", achievements(surferId));
        result.put("recentActivity", activityLogService.recentForSurfer(surferId));
        result.put("recentLessons", completed.stream()
                .sorted(Comparator.comparing((Booking b) -> b.getLessonSlot().getStartTime()).reversed()).limit(5)
                .map(b -> Summary.of("bookingId", b.getId(), "lessonTitle", b.getLessonSlot().getLesson().getTitle(),
                        "schoolName", b.getSchool().getName(), "date", b.getLessonSlot().getStartTime(),
                        "durationMinutes", b.getLessonSlot().getLesson().getDurationMinutes()))
                .toList());
        return result;
    }

    public static String pretty(SkillLevel level) {
        String s = level.name().replace('_', ' ').toLowerCase();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
