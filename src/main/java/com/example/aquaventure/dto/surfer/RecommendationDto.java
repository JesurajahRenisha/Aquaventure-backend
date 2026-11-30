package com.example.aquaventure.dto.surfer;

import java.math.BigDecimal;

import com.example.aquaventure.entity.Currency;
import com.example.aquaventure.entity.SkillLevel;

public class RecommendationDto {

    private Long lessonId;
    private String title;
    private Long schoolId;
    private String schoolName;
    private String locationName;
    private SkillLevel skillLevel;
    private BigDecimal price;
    private Currency currency;
    private String matchReason;

    public Long getLessonId() {
        return lessonId;
    }

    public void setLessonId(Long lessonId) {
        this.lessonId = lessonId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(Long schoolId) {
        this.schoolId = schoolId;
    }

    public String getSchoolName() {
        return schoolName;
    }

    public void setSchoolName(String schoolName) {
        this.schoolName = schoolName;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public SkillLevel getSkillLevel() {
        return skillLevel;
    }

    public void setSkillLevel(SkillLevel skillLevel) {
        this.skillLevel = skillLevel;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Currency getCurrency() {
        return currency;
    }

    public void setCurrency(Currency currency) {
        this.currency = currency;
    }

    public String getMatchReason() {
        return matchReason;
    }

    public void setMatchReason(String matchReason) {
        this.matchReason = matchReason;
    }

    @lombok.Getter
    @lombok.Setter
    private int matchScore;

    @lombok.Getter
    @lombok.Setter
    private java.util.List<String> reasons;

    @lombok.Getter
    @lombok.Setter
    private com.example.aquaventure.entity.LessonType lessonType;

    @lombok.Getter
    @lombok.Setter
    private String imageUrl;

    @lombok.Getter
    @lombok.Setter
    private String schoolLogoUrl;

    @lombok.Getter
    @lombok.Setter
    private Integer durationMinutes;

    @lombok.Getter
    @lombok.Setter
    private Integer maxParticipants;

    @lombok.Getter
    @lombok.Setter
    private Double schoolRating;

    @lombok.Getter
    @lombok.Setter
    private Long locationId;

    @lombok.Getter
    @lombok.Setter
    private String region;

    @lombok.Getter
    @lombok.Setter
    private java.time.Instant nextSlotStart;

    @lombok.Getter
    @lombok.Setter
    private int availableSlots;

    @lombok.Getter
    @lombok.Setter
    private String description;

    /** Instructors who teach the surfer's level, are assigned to the lesson and have open slots. */
    @lombok.Getter
    @lombok.Setter
    private java.util.List<java.util.Map<String, Object>> suitableInstructors;

    /** Open upcoming slots of the suitable instructors. */
    @lombok.Getter
    @lombok.Setter
    private java.util.List<java.util.Map<String, Object>> slots;
}
