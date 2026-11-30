package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;

/**
 * Pure scoring of one lesson against a surfer's preferences (0–100).
 * <pre>
 *   skill level   exact 40 · ALL_LEVELS 25 · mismatch → excluded
 *   location      preferred spot 25 · no preference 10 · elsewhere 0
 *   lesson type   preferred type 15 · no preference 7 · other 0
 *   budget        within 15 · ≤10% over 8 · no budget 8 · further over 0
 *   rating bonus  up to 5 (rating / 5 × 5)
 * </pre>
 */
public final class RecommendationScorer {

    public record Preferences(SkillLevel skillLevel, Long locationId, String locationName, LessonType lessonType,
                              BigDecimal budgetMin, BigDecimal budgetMax) {
    }

    public record Candidate(SkillLevel skillLevel, Long locationId, String locationName, LessonType lessonType,
                            BigDecimal price, Double schoolRating) {
    }

    /** @param score 0–100, or -1 when the lesson must be excluded. */
    public record Result(int score, List<String> reasons) {
        public boolean excluded() {
            return score < 0;
        }
    }

    private RecommendationScorer() {
    }

    public static Result score(Candidate c, Preferences p) {
        List<String> reasons = new ArrayList<>();
        double score = 0;

        if (p.skillLevel() != null) {
            if (c.skillLevel() == p.skillLevel()) {
                score += 40;
                reasons.add("Matches your " + pretty(p.skillLevel()) + " level");
            } else if (c.skillLevel() == SkillLevel.ALL_LEVELS) {
                score += 25;
                reasons.add("Suitable for all levels, including " + pretty(p.skillLevel()));
            } else {
                return new Result(-1, List.of());
            }
        } else {
            score += 20;
        }

        if (p.locationId() == null) {
            score += 10;
        } else if (p.locationId().equals(c.locationId())) {
            score += 25;
            reasons.add("At your preferred spot: " + c.locationName());
        }

        if (p.lessonType() == null) {
            score += 7;
        } else if (p.lessonType() == c.lessonType()) {
            score += 15;
            reasons.add(pretty(c.lessonType()) + " lesson, as you prefer");
        }

        BigDecimal max = p.budgetMax();
        if (max == null) {
            score += 8;
        } else if (c.price().compareTo(max) <= 0) {
            score += 15;
            reasons.add(p.budgetMin() != null
                    ? "Within your budget (LKR " + money(p.budgetMin()) + "–" + money(max) + ")"
                    : "Within your budget (up to LKR " + money(max) + ")");
        } else if (c.price().compareTo(max.multiply(BigDecimal.valueOf(1.10))) <= 0) {
            score += 8;
            reasons.add("Slightly above your budget (LKR " + money(c.price()) + ")");
        }

        if (c.schoolRating() != null) {
            score += Math.max(0, Math.min(5, c.schoolRating())) / 5.0 * 5;
            if (c.schoolRating() >= 4.5) {
                reasons.add("Highly rated school (" + String.format(Locale.ROOT, "%.1f", c.schoolRating()) + "★)");
            }
        }
        return new Result((int) Math.round(Math.min(100, score)), reasons);
    }

    static String money(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(Locale.US).format(amount);
    }

    static String pretty(Enum<?> e) {
        String s = e.name().replace('_', ' ').toLowerCase();
        String[] words = s.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!sb.isEmpty()) {
                sb.append(w.equals("private") || sb.toString().endsWith("Semi") ? "-" : " ");
            }
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
