package com.example.aquaventure.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.example.aquaventure.entity.AchievementCode;
import com.example.aquaventure.repository.spec.Specs;

/**
 * Pure achievement rules, shared by the API and the seed script.
 * <ul>
 *   <li>FIRST_LESSON – first completed lesson</li>
 *   <li>WAVE_RIDER – 5 completed lessons</li>
 *   <li>CONSISTENT_SURFER – lessons in 3 consecutive ISO weeks, or 4+ lessons in one calendar month</li>
 *   <li>PROGRESS_STAR – moved up a skill level (the caller passes when that happened, or null)</li>
 * </ul>
 */
public final class AchievementRules {

    public static final int WAVE_RIDER_LESSONS = 5;

    private AchievementRules() {
    }

    /** @return each earned achievement with the moment it was earned. */
    public static Map<AchievementCode, Instant> evaluate(List<Instant> completedLessonTimes, Instant leveledUpAt) {
        List<Instant> times = new ArrayList<>(completedLessonTimes);
        times.sort(null);
        Map<AchievementCode, Instant> earned = new EnumMap<>(AchievementCode.class);
        if (!times.isEmpty()) {
            earned.put(AchievementCode.FIRST_LESSON, times.get(0));
        }
        if (times.size() >= WAVE_RIDER_LESSONS) {
            earned.put(AchievementCode.WAVE_RIDER, times.get(WAVE_RIDER_LESSONS - 1));
        }
        Instant consistent = consistentSince(times);
        if (consistent != null) {
            earned.put(AchievementCode.CONSISTENT_SURFER, consistent);
        }
        if (leveledUpAt != null) {
            earned.put(AchievementCode.PROGRESS_STAR, leveledUpAt);
        }
        return earned;
    }

    private static Instant consistentSince(List<Instant> sortedTimes) {
        Map<YearMonth, Integer> perMonth = new TreeMap<>();
        Long previousWeek = null;
        int streak = 0;
        for (Instant t : sortedTimes) {
            LocalDate date = t.atZone(Specs.ZONE).toLocalDate();
            YearMonth month = YearMonth.from(date);
            int count = perMonth.merge(month, 1, Integer::sum);
            if (count >= 4) {
                return t;
            }
            long week = weekIndex(date);
            if (previousWeek == null || week > previousWeek + 1) {
                streak = 1;
            } else if (week == previousWeek + 1) {
                streak++;
            }
            previousWeek = week;
            if (streak >= 3) {
                return t;
            }
        }
        return null;
    }

    /** Monotonic week number (ISO week-based year * 53 + week) so consecutive weeks across years work. */
    private static long weekIndex(LocalDate date) {
        return date.get(IsoFields.WEEK_BASED_YEAR) * 53L + date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }
}
