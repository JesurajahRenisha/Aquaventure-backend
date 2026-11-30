package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.aquaventure.entity.AchievementCode;
import com.example.aquaventure.repository.spec.Specs;

class AchievementRulesTest {

    private static Instant on(String date) {
        return LocalDate.parse(date).atTime(7, 0).atZone(Specs.ZONE).toInstant();
    }

    @Test
    void noLessons_noAchievements() {
        assertThat(AchievementRules.evaluate(List.of(), null)).isEmpty();
    }

    @Test
    void firstLesson_awardedAtFirstCompletion() {
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(List.of(on("2026-03-10")), null);

        assertThat(earned).containsOnlyKeys(AchievementCode.FIRST_LESSON);
        assertThat(earned.get(AchievementCode.FIRST_LESSON)).isEqualTo(on("2026-03-10"));
    }

    @Test
    void waveRider_awardedAtFifthLesson() {
        List<Instant> lessons = List.of(on("2026-01-05"), on("2026-02-20"), on("2026-04-11"), on("2026-06-01"), on("2026-08-15"));

        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(lessons, null);

        assertThat(earned.get(AchievementCode.WAVE_RIDER)).isEqualTo(on("2026-08-15"));
        assertThat(earned).doesNotContainKey(AchievementCode.CONSISTENT_SURFER);
    }

    @Test
    void consistentSurfer_threeConsecutiveWeeks() {
        // Mon 2 Mar, Wed 11 Mar, Fri 20 Mar 2026: three consecutive ISO weeks
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(
                List.of(on("2026-03-02"), on("2026-03-11"), on("2026-03-20")), null);

        assertThat(earned.get(AchievementCode.CONSISTENT_SURFER)).isEqualTo(on("2026-03-20"));
    }

    @Test
    void consistentSurfer_fourLessonsInOneMonth() {
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(
                List.of(on("2026-05-01"), on("2026-05-02"), on("2026-05-03"), on("2026-05-30")), null);

        assertThat(earned.get(AchievementCode.CONSISTENT_SURFER)).isEqualTo(on("2026-05-30"));
    }

    @Test
    void gapBreaksTheWeeklyStreak() {
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(
                List.of(on("2026-03-02"), on("2026-03-11"), on("2026-03-30")), null);

        assertThat(earned).doesNotContainKey(AchievementCode.CONSISTENT_SURFER);
    }

    @Test
    void progressStar_whenLevelledUp() {
        Map<AchievementCode, Instant> earned = AchievementRules.evaluate(List.of(), on("2026-07-01"));

        assertThat(earned).containsEntry(AchievementCode.PROGRESS_STAR, on("2026-07-01"));
    }
}
