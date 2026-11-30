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
import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

/** Admin "Platform Overview" dashboard and the Analytics page. */
@Service
public class AdminDashboardService {

    private final SurfSchoolRepository surfSchoolRepository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final AdminSchoolService adminSchoolService;

    public AdminDashboardService(SurfSchoolRepository surfSchoolRepository, UserRepository userRepository,
                                 BookingRepository bookingRepository, ReviewRepository reviewRepository,
                                 AdminSchoolService adminSchoolService) {
        this.surfSchoolRepository = surfSchoolRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
        this.adminSchoolService = adminSchoolService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(String range) {
        Instant monthStart = LocalDate.now(Specs.ZONE).withDayOfMonth(1).atStartOfDay(Specs.ZONE).toInstant();
        Map<String, Object> result = new LinkedHashMap<>();

        long schools = surfSchoolRepository.countByDeletedAtIsNull();
        long schoolsBefore = surfSchoolRepository.countByCreatedAtBeforeAndDeletedAtIsNull(monthStart);
        result.put("totalSchools", stat(schools, schoolsBefore));
        long users = userRepository.countByDeletedAtIsNull();
        result.put("totalUsers", stat(users, userRepository.countByCreatedAtBeforeAndDeletedAtIsNull(monthStart)));
        long bookings = bookingRepository.count();
        result.put("totalBookings", stat(bookings, bookingRepository.countByCreatedAtBefore(monthStart)));
        Double avg = reviewRepository.averageOverall();
        Double avgBefore = reviewRepository.averageOverallBefore(monthStart);
        result.put("averageRating", Summary.of("value", round(avg), "previous", round(avgBefore),
                "change", avg == null || avgBefore == null ? null : round(avg - avgBefore)));

        result.put("pendingApprovals", surfSchoolRepository
                .findTop5ByStatusAndDeletedAtIsNullOrderByCreatedAtDesc(SchoolStatus.PENDING).stream()
                .map(adminSchoolService::toRow).toList());
        result.put("pendingApprovalsCount", surfSchoolRepository.countByStatusAndDeletedAtIsNull(SchoolStatus.PENDING));
        Map<String, Object> breakdown = new LinkedHashMap<>();
        for (SchoolStatus status : SchoolStatus.values()) {
            breakdown.put(status.name(), surfSchoolRepository.countByStatusAndDeletedAtIsNull(status));
        }
        result.put("schoolStatusBreakdown", breakdown);
        result.put("recentBookings", bookingRepository.findTop5ByOrderByCreatedAtDesc().stream()
                .map(b -> Summary.of("id", b.getId(), "bookingRef", b.getBookingRef(),
                        "surferName", fullName(b.getSurfer()), "schoolName", b.getSchool().getName(),
                        "lessonTitle", b.getLessonSlot().getLesson().getTitle(),
                        "date", b.getLessonSlot().getStartTime(), "status", b.getStatus(),
                        "totalPrice", b.getTotalPrice()))
                .toList());
        result.put("platformActivity", platformActivity(range));
        return result;
    }

    /** Bookings and new registrations per day for the last 7 (default), 14 or 30 days. */
    private List<Map<String, Object>> platformActivity(String range) {
        int days = "30d".equals(range) ? 30 : "14d".equals(range) ? 14 : 7;
        LocalDate today = LocalDate.now(Specs.ZONE);
        LocalDate start = today.minusDays(days - 1L);
        Instant from = start.atStartOfDay(Specs.ZONE).toInstant();
        Map<LocalDate, Long> bookingsPerDay = bookingRepository.findByCreatedAtAfter(from).stream()
                .collect(Collectors.groupingBy(b -> day(b.getCreatedAt()), Collectors.counting()));
        Map<LocalDate, Long> usersPerDay = userRepository.findAll(Specs.<User>between("createdAt", start, today)).stream()
                .collect(Collectors.groupingBy(u -> day(u.getCreatedAt()), Collectors.counting()));
        List<Map<String, Object>> series = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(today); d = d.plusDays(1)) {
            series.add(Summary.of("date", d, "label", d.format(DateTimeFormatter.ofPattern("d MMM")),
                    "bookings", bookingsPerDay.getOrDefault(d, 0L), "registrations", usersPerDay.getOrDefault(d, 0L)));
        }
        return series;
    }

    // ------------------------------------------------------------------ analytics

    @Transactional(readOnly = true)
    public Map<String, Object> analytics(String range) {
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
        List<Booking> bookings = bookingRepository.findByCreatedAtAfter(from);
        List<User> newUsers = userRepository.findAll(Specs.<User>between("createdAt", start, today));

        List<LocalDate> buckets = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(today); d = monthly ? d.plusMonths(1) : d.plusDays(1)) {
            buckets.add(d);
        }
        Function<Instant, LocalDate> bucketOf = t -> {
            LocalDate d = day(t);
            return monthly ? d.withDayOfMonth(1) : d;
        };
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(monthly ? "MMM yyyy" : "d MMM");

        List<Map<String, Object>> overTime = new ArrayList<>();
        List<Map<String, Object>> revenue = new ArrayList<>();
        List<Map<String, Object>> usersOverTime = new ArrayList<>();
        for (LocalDate b : buckets) {
            List<Booking> inBucket = bookings.stream().filter(x -> bucketOf.apply(x.getCreatedAt()).equals(b)).toList();
            overTime.add(Summary.of("label", b.format(fmt), "date", b, "bookings", inBucket.size(),
                    "completed", inBucket.stream().filter(x -> x.getStatus() == BookingStatus.COMPLETED).count()));
            BigDecimal rev = bookings.stream()
                    .filter(x -> x.getStatus() == BookingStatus.COMPLETED && x.getCompletedAt() != null
                            && bucketOf.apply(x.getCompletedAt()).equals(b))
                    .map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
            revenue.add(Summary.of("label", b.format(fmt), "date", b, "revenue", rev));
            Map<String, Object> userRow = new LinkedHashMap<>();
            userRow.put("label", b.format(fmt));
            for (Role role : List.of(Role.SURFER, Role.SCHOOL_ADMIN)) {
                userRow.put(role.name(), newUsers.stream()
                        .filter(u -> u.getRole() == role && bucketOf.apply(u.getCreatedAt()).equals(b)).count());
            }
            userRow.put("ADMIN", newUsers.stream()
                    .filter(u -> u.getRole().isAdmin() && bucketOf.apply(u.getCreatedAt()).equals(b)).count());
            usersOverTime.add(userRow);
        }

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (BookingStatus s : BookingStatus.values()) {
            byStatus.put(s.name(), bookings.stream().filter(b -> b.getStatus() == s).count());
        }

        Map<Long, Double> ratingBySchool = new LinkedHashMap<>();
        for (Object[] row : reviewRepository.averagesBySchool()) {
            ratingBySchool.put((Long) row[0], ((Number) row[1]).doubleValue());
        }
        Map<SurfSchool, Long> perSchool = bookings.stream()
                .collect(Collectors.groupingBy(Booking::getSchool, Collectors.counting()));
        List<Map<String, Object>> topSchools = perSchool.entrySet().stream()
                .sorted(Map.Entry.<SurfSchool, Long>comparingByValue().reversed()).limit(5)
                .map(e -> Summary.of("schoolId", e.getKey().getId(), "name", e.getKey().getName(),
                        "bookings", e.getValue(), "averageRating", round(ratingBySchool.get(e.getKey().getId()))))
                .toList();
        Map<String, Long> perLocation = bookings.stream().collect(Collectors.groupingBy(b -> {
            SurfLocation l = b.getLessonSlot().getLocation() != null ? b.getLessonSlot().getLocation()
                    : b.getLessonSlot().getLesson().getLocation();
            return l != null ? l.getName() : "Unknown";
        }, Collectors.counting()));
        List<Map<String, Object>> topLocations = perLocation.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(6)
                .map(e -> Summary.of("name", e.getKey(), "bookings", e.getValue())).toList();

        BigDecimal totalRevenue = bookings.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED)
                .map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("range", r);
        result.put("totals", Summary.of("bookings", bookings.size(), "newUsers", newUsers.size(),
                "revenue", totalRevenue, "completed", byStatus.get("COMPLETED")));
        result.put("bookingsOverTime", overTime);
        result.put("bookingsByStatus", byStatus);
        result.put("topSchools", topSchools);
        result.put("topRatedSchools", ratingBySchool.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed()).limit(5)
                .map(e -> surfSchoolRepository.findById(e.getKey())
                        .map(s -> Summary.of("schoolId", s.getId(), "name", s.getName(), "averageRating", round(e.getValue())))
                        .orElse(null))
                .filter(java.util.Objects::nonNull).toList());
        result.put("topLocations", topLocations);
        result.put("newUsersOverTime", usersOverTime);
        result.put("revenueOverTime", revenue);
        return result;
    }

    private static Map<String, Object> stat(long value, long previous) {
        long change = value - previous;
        Double pct = previous == 0 ? null : Math.round(change * 1000.0 / previous) / 10.0;
        return Summary.of("value", value, "previous", previous, "change", change, "changePercent", pct);
    }

    private static LocalDate day(Instant t) {
        return t.atZone(Specs.ZONE).toLocalDate();
    }

    private static Double round(Double v) {
        return v == null ? null : Math.round(v * 10) / 10.0;
    }

    private static String fullName(User u) {
        return (u.getFirstname() + " " + (u.getLastname() != null ? u.getLastname() : "")).trim();
    }

}
