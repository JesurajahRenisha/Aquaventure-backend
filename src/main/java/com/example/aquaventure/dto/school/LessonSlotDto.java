package com.example.aquaventure.dto.school;

import java.time.Instant;

import com.example.aquaventure.entity.LessonSlotStatus;

public class LessonSlotDto {

    private Long id;
    private Long lessonId;
    private String lessonTitle;
    private Long instructorId;
    private String instructorName;
    private Long locationId;
    private String locationName;
    private Instant startTime;
    private Instant endTime;
    private Integer capacity;
    private int bookedCount;
    private LessonSlotStatus status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getLessonId() {
        return lessonId;
    }

    public void setLessonId(Long lessonId) {
        this.lessonId = lessonId;
    }

    public String getLessonTitle() {
        return lessonTitle;
    }

    public void setLessonTitle(String lessonTitle) {
        this.lessonTitle = lessonTitle;
    }

    public Long getInstructorId() {
        return instructorId;
    }

    public void setInstructorId(Long instructorId) {
        this.instructorId = instructorId;
    }

    public String getInstructorName() {
        return instructorName;
    }

    public void setInstructorName(String instructorName) {
        this.instructorName = instructorName;
    }

    public Long getLocationId() {
        return locationId;
    }

    public void setLocationId(Long locationId) {
        this.locationId = locationId;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public void setStartTime(Instant startTime) {
        this.startTime = startTime;
    }

    public Instant getEndTime() {
        return endTime;
    }

    public void setEndTime(Instant endTime) {
        this.endTime = endTime;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public int getBookedCount() {
        return bookedCount;
    }

    public void setBookedCount(int bookedCount) {
        this.bookedCount = bookedCount;
    }

    public LessonSlotStatus getStatus() {
        return status;
    }

    public void setStatus(LessonSlotStatus status) {
        this.status = status;
    }

    @lombok.Getter
    @lombok.Setter
    private String availability;

    @lombok.Getter
    @lombok.Setter
    private Integer maxCapacity;

    @lombok.Getter
    @lombok.Setter
    private Integer bookedParticipants;

    @lombok.Getter
    @lombok.Setter
    private String lessonImageUrl;

    @lombok.Getter
    @lombok.Setter
    private Integer durationMinutes;

    @lombok.Getter
    @lombok.Setter
    private java.math.BigDecimal price;

}
