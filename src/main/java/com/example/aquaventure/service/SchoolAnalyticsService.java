package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.Review;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.spec.Specs;

/** Provider "Analytics": performance of the signed-in provider's own school. */
@Service
public class SchoolAnalyticsService {

    private final SurfSchoolService surfSchoolService;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;

    public SchoolAnalyticsService(SurfSchoolService surfSchoolService, BookingRepository bookingRepository,
                                  ReviewRepository reviewRepository) {
        this.surfSchoolService = surfSchoolService;
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
    }

    /** range: 7d | 30d (default) | 6m | 1y. Buckets are days, or months for 6m / 1y. */
    @Transactional(readOnly = true)
    public Map<String, Object> analytics(Long ownerId, String range) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        String r = range == null ? "30d" : range;
        LocalDate today = LocalDate.now(Specs.ZONE);
        boolean monthly = r.equals("6m") || r.equals("1y");
        LocalDate start = switch (r) {
            case "7d" -> today.minusDays(6);
            case "6m" -> today.withDayOfMonth(1).minusMonths(5);
            case "1y" -> today.withDayOfMonth(1).minusMonths(11);
            default -> today.minusDays(29);
        };
        Instant from = start.atStartOfDay(Specs.ZONE).toInstant();
        List<Booking> bookings = bookingRepository.findBySchoolIdAndCreatedAtAfter(school.getId(), from);
        List<Booking> completed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED).toList();

        Function<Instant, LocalDate> bucketOf = t -> {
            LocalDate d = t.atZone(Specs.ZONE).toLocalDate();
            return monthly ? d.withDayOfMonth(1) : d;
        };
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(monthly ? "MMM yyyy" : "d MMM");
        List<Map<String, Object>> overTime = new ArrayList<>();
        for (LocalDate b = start; !b.isAfter(today); b = monthly ? b.plusMonths(1) : b.plusDays(1)) {
            LocalDate bucket = b;
            List<Booking> in = bookings.stream().filter(x -> bucketOf.apply(x.getCreatedAt()).equals(bucket)).toList();
            BigDecimal revenue = completed.stream().filter(x -> x.getCompletedAt() != null && bucketOf.apply(x.getCompletedAt()).equals(bucket))
                    .map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
            overTime.add(Summary.of("label", b.format(fmt), "date", b, "bookings", in.size(),
                    "participants", in.stream().mapToInt(Booking::getParticipants).sum(), "revenue", revenue));
        }

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (BookingStatus s : BookingStatus.values()) {
            byStatus.put(s.name(), bookings.stream().filter(b -> b.getStatus() == s).count());
        }

        List<Review> reviews = reviewRepository.findBySchoolIdAndHiddenFalseOrderByCreatedAtDesc(school.getId());
        Map<Long, List<Review>> reviewsByLesson = reviews.stream().filter(rv -> rv.getLesson() != null)
                .collect(Collectors.groupingBy(rv -> rv.getLesson().getId()));
        List<Map<String, Object>> topLessons = bookings.stream()
                .collect(Collectors.groupingBy(b -> b.getLessonSlot().getLesson(), Collectors.toList()))
                .entrySet().stream()
                .map(e -> {
                    List<Review> lr = reviewsByLesson.getOrDefault(e.getKey().getId(), List.of());
                    return Summary.of("lessonId", e.getKey().getId(), "title", e.getKey().getTitle(), "bookings", e.getValue().size(),
                            "revenue", e.getValue().stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED)
                                    .map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add),
                            "averageRating", lr.isEmpty() ? null
                                    : Math.round(lr.stream().mapToInt(Review::getRating).average().orElse(0) * 10) / 10.0);
                })
                .sorted((a, b) -> Integer.compare((Integer) b.get("bookings"), (Integer) a.get("bookings")))
                .toList();
        List<Map<String, Object>> instructors = completed.stream()
                .collect(Collectors.groupingBy(b -> b.getInstructor().getName(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> Summary.of("name", e.getKey(), "lessons", e.getValue())).toList();

        Map<Long, Long> perSurfer = bookings.stream().collect(Collectors.groupingBy(b -> b.getSurfer().getId(), Collectors.counting()));
        long repeat = perSurfer.values().stream().filter(n -> n > 1).count();
        Double avg = reviewRepository.averageForSchool(school.getId());
        BigDecimal revenue = completed.stream().map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        long decided = byStatus.get("ACCEPTED") + byStatus.get("COMPLETED") + byStatus.get("REJECTED");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("range", r);
        result.put("totals", Summary.of("bookings", bookings.size(), "completed", completed.size(), "revenue", revenue,
                "surfers", perSurfer.size(), "repeatSurfers", repeat,
                "acceptanceRate", decided == 0 ? null : Math.round((decided - byStatus.get("REJECTED")) * 1000.0 / decided) / 10.0,
                "averageRating", avg == null ? null : Math.round(avg * 10) / 10.0, "reviewCount", reviews.size()));
        result.put("overTime", overTime);
        result.put("byStatus", byStatus);
        result.put("topLessons", topLessons);
        result.put("instructors", instructors);
        return result;
    }
}
