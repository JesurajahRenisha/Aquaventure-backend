package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.SkillLevel;

class InstructorMatcherTest {

    private final Lesson lesson = lesson(1L, "Group Lesson", SkillLevel.ALL_LEVELS);

    private static Lesson lesson(Long id, String title, SkillLevel level) {
        Lesson l = new Lesson();
        l.setId(id);
        l.setTitle(title);
        l.setSkillLevel(level);
        return l;
    }

    private static Instructor instructor(long id, String name, int years, InstructorStatus status, SkillLevel... levels) {
        Instructor i = new Instructor();
        i.setId(id);
        i.setName(name);
        i.setExperienceYears(years);
        i.setSkillLevelsTaught(Set.of(levels));
        i.setStatus(status);
        return i;
    }

    private static LessonSlot slot(Lesson lesson, Instructor instructor, int daysAhead) {
        LessonSlot s = new LessonSlot();
        s.setLesson(lesson);
        s.setInstructor(instructor);
        s.setStartTime(Instant.now().plus(daysAhead, ChronoUnit.DAYS));
        s.setEndTime(Instant.now().plus(daysAhead, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS));
        s.setCapacity(6);
        return s;
    }

    @Test
    void keepsOnlyActiveInstructorsTeachingTheSurfersLevel() {
        Instructor beginnerCoach = instructor(1, "John", 5, InstructorStatus.ACTIVE, SkillLevel.BEGINNER);
        Instructor advancedOnly = instructor(2, "Max", 9, InstructorStatus.ACTIVE, SkillLevel.ADVANCED);
        Instructor onLeave = instructor(3, "Lena", 7, InstructorStatus.ON_LEAVE, SkillLevel.BEGINNER);

        List<InstructorMatcher.Match> matches = InstructorMatcher.suitable(SkillLevel.BEGINNER, lesson,
                List.of(slot(lesson, beginnerCoach, 1), slot(lesson, advancedOnly, 2), slot(lesson, onLeave, 3)));

        assertThat(matches).extracting(m -> m.instructor().getName()).containsExactly("John");
        assertThat(matches.get(0).reasons()).contains("Teaches Beginner surfers", "Assigned to Group Lesson", "1 open slot");
    }

    @Test
    void instructorsWithoutOpenSlotsForTheLessonAreNotAvailable() {
        Instructor assigned = instructor(1, "John", 5, InstructorStatus.ACTIVE, SkillLevel.BEGINNER);
        Instructor otherLessonOnly = instructor(2, "Sarah", 4, InstructorStatus.ACTIVE, SkillLevel.BEGINNER);
        Lesson other = lesson(2L, "Kids Session", SkillLevel.BEGINNER);

        List<InstructorMatcher.Match> matches = InstructorMatcher.suitable(SkillLevel.BEGINNER, lesson,
                List.of(slot(lesson, assigned, 1), slot(other, otherLessonOnly, 1)));

        assertThat(matches).extracting(m -> m.instructor().getName()).containsExactly("John");
    }

    @Test
    void groupsSlotsPerInstructorAndSortsByExperience() {
        Instructor junior = instructor(1, "Kasun", 2, InstructorStatus.ACTIVE, SkillLevel.INTERMEDIATE);
        Instructor senior = instructor(2, "Ramesh", 6, InstructorStatus.ACTIVE, SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED);

        List<InstructorMatcher.Match> matches = InstructorMatcher.suitable(SkillLevel.INTERMEDIATE, lesson,
                List.of(slot(lesson, junior, 1), slot(lesson, senior, 1), slot(lesson, senior, 2)));

        assertThat(matches).extracting(m -> m.instructor().getName()).containsExactly("Ramesh", "Kasun");
        assertThat(matches.get(0).slots()).hasSize(2);
    }

    @Test
    void unknownSurferLevelFallsBackToTheLessonLevel() {
        Lesson beginnerLesson = lesson(3L, "Beginner Lesson", SkillLevel.BEGINNER);
        Instructor advancedOnly = instructor(1, "Max", 9, InstructorStatus.ACTIVE, SkillLevel.ADVANCED);

        assertThat(InstructorMatcher.suitable(null, beginnerLesson, List.of(slot(beginnerLesson, advancedOnly, 1)))).isEmpty();
    }
}
