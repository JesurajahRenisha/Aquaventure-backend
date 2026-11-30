package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.service.RecommendationScorer.Candidate;
import com.example.aquaventure.service.RecommendationScorer.Preferences;

class RecommendationScorerTest {

    private final Preferences prefs = new Preferences(SkillLevel.BEGINNER, 1L, "Arugam Bay", LessonType.PRIVATE,
            BigDecimal.valueOf(5000), BigDecimal.valueOf(10000));

    private Candidate candidate(SkillLevel level, Long locationId, LessonType type, int price, Double rating) {
        return new Candidate(level, locationId, locationId != null && locationId == 1L ? "Arugam Bay" : "Weligama", type,
                BigDecimal.valueOf(price), rating);
    }

    @Test
    void perfectMatchScoresNearlyHundred() {
        var result = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 1L, LessonType.PRIVATE, 9000, 5.0), prefs);

        assertThat(result.score()).isEqualTo(100);
        assertThat(result.reasons()).contains("Matches your Beginner level", "At your preferred spot: Arugam Bay",
                "Private lesson, as you prefer", "Within your budget (LKR 5,000–10,000)", "Highly rated school (5.0★)");
    }

    @Test
    void skillMismatchIsExcluded() {
        assertThat(RecommendationScorer.score(candidate(SkillLevel.ADVANCED, 1L, LessonType.PRIVATE, 9000, null), prefs)
                .excluded()).isTrue();
    }

    @Test
    void allLevelsScoresBelowExactLevel() {
        int exact = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 2L, LessonType.GROUP, 5000, null), prefs).score();
        int all = RecommendationScorer.score(candidate(SkillLevel.ALL_LEVELS, 2L, LessonType.GROUP, 5000, null), prefs).score();

        assertThat(all).isLessThan(exact);
    }

    @Test
    void slightlyOverBudgetGetsSmallPenalty_farOverGetsNone() {
        int within = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 2L, LessonType.GROUP, 10000, null), prefs).score();
        var slightly = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 2L, LessonType.GROUP, 10900, null), prefs);
        int farOver = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 2L, LessonType.GROUP, 20000, null), prefs).score();

        assertThat(within).isGreaterThan(slightly.score());
        assertThat(slightly.score()).isGreaterThan(farOver);
        assertThat(slightly.reasons()).anyMatch(r -> r.startsWith("Slightly above your budget"));
    }

    @Test
    void semiPrivateLabelIsReadable() {
        var p = new Preferences(SkillLevel.BEGINNER, null, null, LessonType.SEMI_PRIVATE, null, null);
        var result = RecommendationScorer.score(candidate(SkillLevel.BEGINNER, 2L, LessonType.SEMI_PRIVATE, 7000, null), p);

        assertThat(result.reasons()).contains("Semi-Private lesson, as you prefer");
    }
}
