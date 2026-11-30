package com.example.aquaventure.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.RevenueSummaryDto;
import com.example.aquaventure.dto.school.SchoolDashboardDto;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.LessonSlotStatus;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.mapper.LessonSlotMapper;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class SchoolDashboardService {

    private static final int UPCOMING_LESSONS_LIMIT = 10;

    private final SurfSchoolService surfSchoolService;
    private final BookingRepository bookingRepository;
    private final LessonSlotRepository lessonSlotRepository;
    private final LessonRepository lessonRepository;
    private final ReviewRepository reviewRepository;
    private final ActivityLogService activityLogService;

    public SchoolDashboardService(SurfSchoolService surfSchoolService, BookingRepository bookingRepository,
                                   LessonSlotRepository lessonSlotRepository, LessonRepository lessonRepository,
                                   ReviewRepository reviewRepository, ActivityLogService activityLogService) {
        this.surfSchoolService = surfSchoolService;
        this.bookingRepository = bookingRepository;
        this.lessonSlotRepository = lessonSlotRepository;
        this.lessonRepository = lessonRepository;
        this.reviewRepository = reviewRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public SchoolDashboardDto getDashboard(Long ownerId) {
        return getDashboard(ownerId, "weekly");
    }

    @Transactional(readOnly = true)
    public SchoolDashboardDto getDashboard(Long ownerId, String range) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Long schoolId = school.getId();
        Instant now = Instant.now();
        SchoolDashboardDto dto = new SchoolDashboardDto();

        // legacy fields
        dto.setPendingBookingsCount(bookingRepository.countBySchoolIdAndStatus(schoolId, BookingStatus.PENDING));
        dto.setUpcomingLessons(LessonSlotMapper.toDtoList(
                lessonSlotRepository.findByLessonSchoolIdAndStatusAndStartTimeAfterOrderByStartTimeAsc(
                        schoolId, LessonSlotStatus.OPEN, now, PageRequest.of(0, UPCOMING_LESSONS_LIMIT))));
        RevenueSummaryDto revenue = new RevenueSummaryDto();
        revenue.setTotalRevenue(bookingRepository.sumRevenueForSchool(schoolId));
        revenue.setRevenueThisMonth(bookingRepository.sumRevenueForSchoolSince(schoolId, startOfMonth()));
        revenue.setCompletedBookingsCount(bookingRepository.countBySchoolIdAndStatus(schoolId, BookingStatus.COMPLETED));
        dto.setRevenue(revenue);

        // new fields
        dto.setSchoolName(school.getName());
        dto.setSchoolStatus(school.getStatus());
        dto.setTotalLessons(lessonRepository.count(Specs.<Lesson>eq("school.id", schoolId)));
        dto.setTotalBookings(bookingRepository.countBySchoolId(schoolId));
        dto.setPendingRequests(dto.getPendingBookingsCount());
        dto.setCompletedLessons(revenue.getCompletedBookingsCount());
        Specification<Booking> upcomingAccepted = Specs.<Booking>eq("school.id", schoolId)
                .and(Specs.eq("status", BookingStatus.ACCEPTED))
                .and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("lessonSlot").get("startTime"),
                        LocalDate.now(Specs.ZONE).atStartOfDay(Specs.ZONE).toInstant()));
        dto.setUpcomingLessonsCount(bookingRepository.count(upcomingAccepted));
        Double avg = reviewRepository.averageForSchool(schoolId);
        dto.setAverageRating(avg == null ? null : Math.round(avg * 10) / 10.0);
        dto.setReviewCount(reviewRepository.countForSchool(schoolId));

        // Occupancy: booked / capacity over the last 30 days and next 30 days of slots.
        List<LessonSlot> window = lessonSlotRepository.findAll(Specs.<LessonSlot>eq("lesson.school.id", schoolId)
                .and(Specs.between("startTime", LocalDate.now(Specs.ZONE).minusDays(30), LocalDate.now(Specs.ZONE).plusDays(30)))
                .and((root, query, cb) -> cb.notEqual(root.get("status"), LessonSlotStatus.CANCELLED)));
        int capacity = window.stream().mapToInt(LessonSlot::getCapacity).sum();
        int booked = window.stream().mapToInt(LessonSlot::getBookedCount).sum();
        dto.setOccupancyRate(capacity == 0 ? 0.0 : Math.round(booked * 1000.0 / capacity) / 10.0);

        dto.setUpcomingLessonsList(LessonSlotMapper.toDtoList(lessonSlotRepository.findAll(
                Specs.<LessonSlot>eq("lesson.school.id", schoolId)
                        .and((root, query, cb) -> cb.greaterThan(root.get("startTime"), now))
                        .and((root, query, cb) -> cb.greaterThan(root.get("bookedCount"), 0)),
                PageRequest.of(0, 5, Sort.by("startTime"))).getContent()));
        dto.setBookingOverview(overview(schoolId, range));
        dto.setRecentActivity(activityLogService.recentForSchool(schoolId));
        return dto;
    }

    /** Bookings created vs lessons (slots) held per week (last 8 weeks) or per month (last 6 months). */
    private List<Map<String, Object>> overview(Long schoolId, String range) {
        boolean monthly = "monthly".equalsIgnoreCase(range);
        LocalDate today = LocalDate.now(Specs.ZONE);
        LocalDate start = monthly ? today.withDayOfMonth(1).minusMonths(5)
                : today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(7);
        Instant from = start.atStartOfDay(Specs.ZONE).toInstant();
        List<Booking> bookings = bookingRepository.findBySchoolIdAndCreatedAtAfter(schoolId, from);
        List<LessonSlot> slots = lessonSlotRepository.findAll(Specs.<LessonSlot>eq("lesson.school.id", schoolId)
                .and(Specs.between("startTime", start, today))
                .and((root, query, cb) -> cb.greaterThan(root.get("bookedCount"), 0)));

        List<Map<String, Object>> series = new ArrayList<>();
        int buckets = monthly ? 6 : 8;
        for (int i = 0; i < buckets; i++) {
            LocalDate bStart = monthly ? start.plusMonths(i) : start.plusWeeks(i);
            LocalDate bEnd = monthly ? bStart.plusMonths(1) : bStart.plusWeeks(1);
            long b = bookings.stream().filter(x -> inBucket(x.getCreatedAt(), bStart, bEnd)).count();
            long l = slots.stream().filter(x -> inBucket(x.getStartTime(), bStart, bEnd)).count();
            String label = monthly ? bStart.format(DateTimeFormatter.ofPattern("MMM"))
                    : bStart.format(DateTimeFormatter.ofPattern("d MMM"));
            series.add(Summary.of("label", label, "start", bStart, "bookings", b, "lessons", l));
        }
        return series;
    }

    private static boolean inBucket(Instant t, LocalDate start, LocalDate end) {
        LocalDate d = t.atZone(Specs.ZONE).toLocalDate();
        return !d.isBefore(start) && d.isBefore(end);
    }

    private Instant startOfMonth() {
        return Instant.now().atZone(ZoneOffset.UTC).with(ChronoField.DAY_OF_MONTH, 1)
                .withHour(0).withMinute(0).withSecond(0).withNano(0).toInstant();
    }
}
