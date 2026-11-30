package com.example.aquaventure.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.SkillLevel;

/**
 * Rule-based instructor recommendation (no AI). An instructor is suitable for a surfer and a lesson when:
 * <ol>
 *   <li>the instructor is ACTIVE,</li>
 *   <li>they teach the surfer's skill level (or the lesson's level if the surfer's is unknown),</li>
 *   <li>they are assigned to the lesson – i.e. they run slots for it – and</li>
 *   <li>they are available: at least one of those slots is in the future and still has room.</li>
 * </ol>
 */
public final class InstructorMatcher {

    public record Match(Instructor instructor, List<LessonSlot> slots, List<String> reasons) {
    }

    private InstructorMatcher() {
    }

    /**
     * @param futureOpenSlots the lesson's upcoming slots that still have space (rule 4)
     * @return suitable instructors, most experienced first, each with their own open slots
     */
    public static List<Match> suitable(SkillLevel surferLevel, Lesson lesson, List<LessonSlot> futureOpenSlots) {
        SkillLevel level = surferLevel != null ? surferLevel
                : lesson.getSkillLevel() != SkillLevel.ALL_LEVELS ? lesson.getSkillLevel() : null;
        Map<Instructor, List<LessonSlot>> byInstructor = new LinkedHashMap<>();
        for (LessonSlot slot : futureOpenSlots) {
            if (slot.getLesson() == null || slot.getLesson().getId().equals(lesson.getId())) {
                byInstructor.computeIfAbsent(slot.getInstructor(), k -> new ArrayList<>()).add(slot);
            }
        }
        List<Match> matches = new ArrayList<>();
        for (Map.Entry<Instructor, List<LessonSlot>> e : byInstructor.entrySet()) {
            Instructor ins = e.getKey();
            if (ins.getStatus() != InstructorStatus.ACTIVE) {
                continue;
            }
            if (level != null && !ins.getSkillLevelsTaught().contains(level)) {
                continue;
            }
            List<String> reasons = new ArrayList<>();
            reasons.add(level != null ? "Teaches " + ProgressTrackerService.pretty(level) + " surfers" : "Teaches this lesson's level");
            reasons.add("Assigned to " + lesson.getTitle());
            reasons.add(e.getValue().size() + " open slot" + (e.getValue().size() > 1 ? "s" : ""));
            matches.add(new Match(ins, e.getValue(), reasons));
        }
        matches.sort(Comparator.comparing((Match m) -> m.instructor().getExperienceYears() == null ? 0 : m.instructor().getExperienceYears())
                .reversed().thenComparing(m -> m.instructor().getName()));
        return matches;
    }
}
