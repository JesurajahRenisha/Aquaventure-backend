package com.example.aquaventure.dto.school;

import java.util.List;

public class SchoolDashboardDto {

    private long pendingBookingsCount;
    private List<LessonSlotDto> upcomingLessons;
    private RevenueSummaryDto revenue;

    public long getPendingBookingsCount() {
        return pendingBookingsCount;
    }

    public void setPendingBookingsCount(long pendingBookingsCount) {
        this.pendingBookingsCount = pendingBookingsCount;
    }

    public List<LessonSlotDto> getUpcomingLessons() {
        return upcomingLessons;
    }

    public void setUpcomingLessons(List<LessonSlotDto> upcomingLessons) {
        this.upcomingLessons = upcomingLessons;
    }

    public RevenueSummaryDto getRevenue() {
        return revenue;
    }

    public void setRevenue(RevenueSummaryDto revenue) {
        this.revenue = revenue;
    }

    @lombok.Getter
    @lombok.Setter
    private String schoolName;

    @lombok.Getter
    @lombok.Setter
    private com.example.aquaventure.entity.SchoolStatus schoolStatus;

    @lombok.Getter
    @lombok.Setter
    private long totalLessons;

    @lombok.Getter
    @lombok.Setter
    private long totalBookings;

    @lombok.Getter
    @lombok.Setter
    private long pendingRequests;

    @lombok.Getter
    @lombok.Setter
    private long completedLessons;

    @lombok.Getter
    @lombok.Setter
    private long upcomingLessonsCount;

    @lombok.Getter
    @lombok.Setter
    private Double averageRating;

    @lombok.Getter
    @lombok.Setter
    private long reviewCount;

    @lombok.Getter
    @lombok.Setter
    private Double occupancyRate;

    @lombok.Getter
    @lombok.Setter
    private java.util.List<LessonSlotDto> upcomingLessonsList;

    @lombok.Getter
    @lombok.Setter
    private java.util.List<java.util.Map<String, Object>> bookingOverview;

    @lombok.Getter
    @lombok.Setter
    private java.util.List<com.example.aquaventure.dto.portal.ActivityDto> recentActivity;
}
