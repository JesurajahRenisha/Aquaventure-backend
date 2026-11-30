package com.example.aquaventure.seed;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.aquaventure.entity.*;
import com.example.aquaventure.repository.*;
import com.example.aquaventure.repository.spec.Specs;
import com.example.aquaventure.service.BookingRules;
import com.example.aquaventure.service.ProgressTrackerService;
import com.example.aquaventure.service.SurfConditionService;

/**
 * Demo seed for the whole platform with realistic Sri Lankan surf data. Run with the {@code seed} profile:
 * <pre>
 *   ./mvnw spring-boot:run -Dspring-boot.run.profiles=seed                               (seed)
 *   ./mvnw spring-boot:run -Dspring-boot.run.profiles=seed -Dspring-boot.run.arguments=--seed.reset=true   (seed:reset)
 * </pre>
 * Idempotent: users, locations, schools, instructors, lessons and equipment are upserted on their natural
 * keys (email, name, ...). Booking history (slots, bookings, reviews, progress, activity) is generated only
 * when no bookings exist yet, so running twice never duplicates it; {@code seed:reset} wipes and regenerates
 * everything with dates relative to today.
 */
@Component
@Profile("seed")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    static final String ADMIN_PASSWORD = "Admin@123";
    static final String SCHOOL_PASSWORD = "School@123";
    static final String SURFER_PASSWORD = "Surfer@123";
    static final String DEMO_SURFER_EMAIL = "amal@aquaventure.lk";

    private static final String[] COLORS = {"#1A73E8", "#0EA5E9", "#16A34A", "#7C3AED", "#F59E0B", "#DC2626",
            "#0891B2", "#DB2777", "#0B1F3A", "#65A30D"};

    private final UserRepository userRepository;
    private final SurfLocationRepository locationRepository;
    private final SurfSchoolRepository schoolRepository;
    private final InstructorRepository instructorRepository;
    private final LessonRepository lessonRepository;
    private final LessonSlotRepository slotRepository;
    private final EquipmentRepository equipmentRepository;
    private final SurferProfileRepository profileRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final ReportRepository reportRepository;
    private final SkillProgressRepository skillProgressRepository;
    private final SurfConditionSnapshotRepository snapshotRepository;
    private final SurferAchievementRepository surferAchievementRepository;
    private final ProgressTrackerService progressTrackerService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ConfigurableApplicationContext context;

    private final Path assetsDir;
    private final Path uploadsDir;
    private final boolean reset;
    private final boolean exitAfter;

    private final Random rnd = new Random(20260417L);
    private final Set<String> missingAssets = new LinkedHashSet<>();
    private final Map<String, Integer> created = new LinkedHashMap<>();
    private LocalDate today;
    private Instant now;

    public DemoDataSeeder(UserRepository userRepository, SurfLocationRepository locationRepository,
                          SurfSchoolRepository schoolRepository, InstructorRepository instructorRepository,
                          LessonRepository lessonRepository, LessonSlotRepository slotRepository,
                          EquipmentRepository equipmentRepository, SurferProfileRepository profileRepository,
                          BookingRepository bookingRepository, ReviewRepository reviewRepository,
                          ReportRepository reportRepository, SkillProgressRepository skillProgressRepository,
                          SurfConditionSnapshotRepository snapshotRepository,
                          SurferAchievementRepository surferAchievementRepository,
                          ProgressTrackerService progressTrackerService, PasswordEncoder passwordEncoder,
                          JdbcTemplate jdbc, TransactionTemplate tx, ConfigurableApplicationContext context,
                          @Value("${seed.assets-dir:./seed-assets}") String assetsDir,
                          @Value("${app.storage.local.base-dir:./uploads}") String uploadsDir,
                          @Value("${seed.reset:false}") boolean reset,
                          @Value("${seed.exit-after:true}") boolean exitAfter) {
        this.userRepository = userRepository;
        this.locationRepository = locationRepository;
        this.schoolRepository = schoolRepository;
        this.instructorRepository = instructorRepository;
        this.lessonRepository = lessonRepository;
        this.slotRepository = slotRepository;
        this.equipmentRepository = equipmentRepository;
        this.profileRepository = profileRepository;
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
        this.reportRepository = reportRepository;
        this.skillProgressRepository = skillProgressRepository;
        this.snapshotRepository = snapshotRepository;
        this.surferAchievementRepository = surferAchievementRepository;
        this.progressTrackerService = progressTrackerService;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
        this.tx = tx;
        this.context = context;
        this.assetsDir = Path.of(assetsDir).toAbsolutePath().normalize();
        this.uploadsDir = Path.of(uploadsDir).toAbsolutePath().normalize();
        this.reset = reset;
        this.exitAfter = exitAfter;
    }

    @Override
    public void run(ApplicationArguments args) {
        today = LocalDate.now(Specs.ZONE);
        now = Instant.now();
        long started = System.currentTimeMillis();
        log.info("=== AquaVenture demo seed ({}) – assets from {}", reset ? "reset" : "seed", assetsDir);
        try {
            if (reset) {
                wipe();
            }
            listAssets();
            tx.executeWithoutResult(status -> seedAll());
            printSummary(System.currentTimeMillis() - started);
        } catch (RuntimeException e) {
            log.error("Seeding failed", e);
            if (exitAfter) {
                System.exit(SpringApplication.exit(context, () -> 1));
            }
            throw e;
        }
        if (exitAfter) {
            System.exit(SpringApplication.exit(context, () -> 0));
        }
    }

    // ======================================================================================= reset

    private static final List<String> WIPE_ORDER = List.of(
            "notifications", "surfer_achievements", "activity_logs", "school_activity_logs", "reports", "reviews",
            "progress_entries", "skill_progress", "booking_equipment_items", "bookings", "lesson_slots", "lessons",
            "equipment", "instructor_certifications", "instructor_languages", "instructor_skill_levels", "instructors",
            "surf_condition_snapshots", "surfer_profiles", "surf_school_documents", "surf_school_images",
            "surf_school_locations", "surf_schools", "surf_location_skill_levels", "surf_locations", "users");

    private void wipe() {
        log.info("Wiping seeded tables in foreign-key order ...");
        tx.executeWithoutResult(status -> {
            for (String table : WIPE_ORDER) {
                int n = jdbc.update("DELETE FROM " + table);
                log.info("  {} – {} rows deleted", table, n);
            }
            for (String table : WIPE_ORDER) {
                Integer hasId = jdbc.queryForObject("SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = 'id'", Integer.class, table);
                if (hasId == null || hasId == 0) {
                    continue;
                }
                String seq = jdbc.queryForObject("SELECT pg_get_serial_sequence(?, 'id')", String.class, table);
                if (seq != null) {
                    jdbc.execute("ALTER SEQUENCE " + seq + " RESTART WITH 1");
                }
            }
        });
    }

    // ======================================================================================= orchestration

    private final Map<String, SurfLocation> spots = new LinkedHashMap<>();
    private final Map<String, SurfSchool> schools = new LinkedHashMap<>();
    private final Map<Long, List<Lesson>> lessonsBySchool = new HashMap<>();
    private final Map<Long, List<Instructor>> instructorsBySchool = new HashMap<>();
    private final List<User> surfers = new ArrayList<>();
    private final Map<Long, Instant> userCreatedAt = new HashMap<>();
    private final List<User> admins = new ArrayList<>();
    private final Map<Long, Instant> schoolCreatedAt = new HashMap<>();

    private void seedAll() {
        seedAdmins();
        seedLocations();
        seedSchools();
        seedSurfers();
        if (bookingRepository.count() > 0) {
            log.info("Booking history already exists – keeping it (run seed:reset to regenerate with fresh dates).");
            return;
        }
        seedConditions();
        List<Booking> bookings = seedSlotsAndBookings();
        seedReviews(bookings);
        seedReports();
        seedProgressAndAchievements(bookings);
        seedActivity(bookings);
        seedNotifications(bookings);
        fixRegistrationDates(bookings);
    }

    // ======================================================================================= users

    private User upsertUser(String email, String first, String last, Role role, String password, String phone,
                            String country, UserStatus status, String statusReason, Instant createdAt, String pictureUrl) {
        User user = userRepository.findByEmail(email).orElse(null);
        boolean isNew = user == null;
        if (isNew) {
            user = new User();
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(password));
            count("users");
        }
        user.setFirstname(first);
        user.setLastname(last);
        user.setRole(role);
        user.setPhone(phone);
        user.setCountry(country);
        user.setNationality(country);
        user.setLocal("Sri Lanka".equals(country));
        user.setStatus(status);
        user.setStatusReason(statusReason);
        user.setDeletedAt(null);
        if (pictureUrl != null) {
            user.setProfilePictureUrl(pictureUrl);
        }
        user = userRepository.save(user);
        userCreatedAt.put(user.getId(), createdAt);
        return user;
    }

    private void seedAdmins() {
        admins.add(upsertUser("admin@aquaventure.lk", "Platform", "Admin", Role.PLATFORM_ADMIN, ADMIN_PASSWORD,
                "+94 11 234 5678", "Sri Lanka", UserStatus.ACTIVE, null, daysAgo(420), avatar("Platform Admin", 0)));
        admins.add(upsertUser("community@aquaventure.lk", "Shehan", "Wijeratne", Role.COMMUNITY_ADMIN, ADMIN_PASSWORD,
                "+94 77 111 2233", "Sri Lanka", UserStatus.ACTIVE, null, daysAgo(380), avatar("Shehan Wijeratne", 1)));
        admins.add(upsertUser("nadeeka@aquaventure.lk", "Nadeeka", "Ratnayake", Role.COMMUNITY_ADMIN, ADMIN_PASSWORD,
                "+94 71 222 3344", "Sri Lanka", UserStatus.ACTIVE, null, daysAgo(300), avatar("Nadeeka Ratnayake", 2)));
        admins.add(upsertUser("rizwan@aquaventure.lk", "Rizwan", "Hameed", Role.COMMUNITY_ADMIN, ADMIN_PASSWORD,
                "+94 76 333 4455", "Sri Lanka", UserStatus.ACTIVE, null, daysAgo(25), avatar("Rizwan Hameed", 3)));
    }

    private void seedSurfers() {
        List<SurfLocation> active = spots.values().stream().filter(SurfLocation::isActive).toList();
        String[] experiences = {"Less than 6 months", "6–12 months", "1–3 years", "3+ years"};
        String[] boards = {"Soft-top", "Longboard", "Funboard", "Shortboard", "Fish", "No preference"};
        String[] relationships = {"Mother", "Father", "Partner", "Sister", "Brother", "Friend"};
        LessonType[] types = {LessonType.GROUP, LessonType.PRIVATE, LessonType.SEMI_PRIVATE, LessonType.GROUP, LessonType.SURF_CAMP};
        for (int i = 0; i < DemoSeedData.SURFERS.size(); i++) {
            DemoSeedData.Person p = DemoSeedData.SURFERS.get(i);
            boolean demo = i == 0;
            String email = demo ? DEMO_SURFER_EMAIL
                    : (p.first() + "." + p.last()).toLowerCase().replace(" ", "") + "@example.com";
            UserStatus status = i >= 34 && i <= 36 ? UserStatus.SUSPENDED : i >= 37 && i <= 38 ? UserStatus.BLOCKED : UserStatus.ACTIVE;
            String reason = status == UserStatus.SUSPENDED ? "Repeated no-shows for booked lessons"
                    : status == UserStatus.BLOCKED ? "Abusive messages to school staff" : null;
            Instant registered = demo ? daysAgo(200) : daysAgo(10 + rnd.nextInt(350));
            String picture = demo || rnd.nextInt(10) < 6 ? avatar(p.first() + " " + p.last(), i) : null;
            User user = upsertUser(email, p.first(), p.last(), Role.SURFER, SURFER_PASSWORD, phoneFor(p.country()),
                    p.country(), status, reason, registered, picture);
            surfers.add(user);

            SurferProfile profile = profileRepository.findByUserId(user.getId()).orElseGet(SurferProfile::new);
            if (profile.getId() == null) {
                count("surfer_profiles");
            }
            profile.setUser(user);
            if (demo) {
                profile.setSkillLevel(SkillLevel.INTERMEDIATE);
                profile.setSurfingExperience("1–3 years");
                profile.setPreferredLocation(spots.get("arugam-bay"));
                profile.setPreferredLessonType(LessonType.PRIVATE);
                profile.setBudgetMin(BigDecimal.valueOf(5000));
                profile.setBudgetMax(BigDecimal.valueOf(12000));
                profile.setBoardTypePreference("Funboard");
                profile.setBio("Colombo-based surfer who spends every season in Arugam Bay. Working on my cutbacks!");
                profile.setEmergencyContactName("Kumari Perera");
                profile.setEmergencyContactNumber("+94 77 765 4321");
                profile.setEmergencyContactRelationship("Mother");
            } else {
                int levelRoll = rnd.nextInt(10);
                profile.setSkillLevel(levelRoll < 5 ? SkillLevel.BEGINNER : levelRoll < 8 ? SkillLevel.INTERMEDIATE : SkillLevel.ADVANCED);
                profile.setSurfingExperience(experiences[Math.min(3, profile.getSkillLevel().ordinal() + rnd.nextInt(2))]);
                profile.setPreferredLocation(rnd.nextInt(10) < 8 ? active.get(rnd.nextInt(active.size())) : null);
                profile.setPreferredLessonType(rnd.nextInt(10) < 8 ? types[rnd.nextInt(types.length)] : null);
                int min = 3000 + rnd.nextInt(4) * 1000;
                profile.setBudgetMin(BigDecimal.valueOf(min));
                profile.setBudgetMax(BigDecimal.valueOf(min + 5000 + rnd.nextInt(4) * 2500));
                profile.setBoardTypePreference(boards[rnd.nextInt(boards.length)]);
                profile.setBio(DemoSeedData.BIOS[i % DemoSeedData.BIOS.length]);
                if (i % 2 == 0) {
                    profile.setEmergencyContactName(DemoSeedData.SURFERS.get((i + 7) % DemoSeedData.SURFERS.size()).first() + " " + p.last());
                    profile.setEmergencyContactNumber(phoneFor(p.country()));
                    profile.setEmergencyContactRelationship(relationships[rnd.nextInt(relationships.length)]);
                }
            }
            profileRepository.save(profile);
        }
    }

    // ======================================================================================= locations

    private void seedLocations() {
        for (DemoSeedData.Spot s : DemoSeedData.SPOTS) {
            SurfLocation loc = locationRepository.findByNameIgnoreCase(s.name()).orElseGet(SurfLocation::new);
            if (loc.getId() == null) {
                count("surf_locations");
            }
            loc.setName(s.name());
            loc.setRegion(s.region());
            loc.setArea(s.area());
            loc.setLatitude(s.lat());
            loc.setLongitude(s.lng());
            loc.setWaveType(s.waveType());
            loc.setBestSeason(s.season());
            loc.setSkillLevels(new HashSet<>(s.levels()));
            loc.setDescription(s.description());
            loc.setActive(s.active());
            loc.setImageUrl(image("locations", s.slug(), s.name()));
            spots.put(s.slug(), locationRepository.save(loc));
        }
    }

    private void seedConditions() {
        boolean southSeason = today.getMonthValue() >= 11 || today.getMonthValue() <= 4;
        String[] tides = {"Rising", "High", "Falling", "Low"};
        int[] codes = {0, 1, 1, 2, 2, 3, 61, 80};
        for (DemoSeedData.Spot s : DemoSeedData.SPOTS) {
            SurfLocation loc = spots.get(s.slug());
            if (!loc.isActive()) {
                continue;
            }
            boolean inSeason = DemoSeedData.SOUTH.equals(s.region()) == southSeason;
            for (int d = -7; d <= 5; d++) {
                LocalDate date = today.plusDays(d);
                double wave = inSeason ? 1.0 + rnd.nextDouble() * 1.5 : 0.5 + rnd.nextDouble() * 0.8;
                double period = 8 + rnd.nextInt(7) + rnd.nextDouble();
                double wind = 5 + rnd.nextDouble() * 20;
                int code = codes[rnd.nextInt(codes.length)];
                SurfConditionSnapshot snap = snapshotRepository.findByLocationIdAndForecastDate(loc.getId(), date)
                        .orElseGet(SurfConditionSnapshot::new);
                snap.setLocation(loc);
                snap.setForecastDate(date);
                snap.setWaveHeightM(round1(wave));
                snap.setWavePeriodS(round1(period));
                snap.setWindSpeedKmh(round1(wind));
                snap.setWindDirection(SurfConditionService.compass(rnd.nextInt(360)));
                snap.setTemperatureC(round1(26 + rnd.nextDouble() * 5));
                snap.setWeatherCode(code);
                snap.setWeatherSummary(SurfConditionService.weatherSummary(code));
                snap.setTide(tides[Math.floorMod(d + s.slug().length(), tides.length)]);
                snap.setRating(SurfConditionService.rating(wave, period, wind));
                snap.setSource("SEED");
                snap.setRecordedAt(date.atTime(6, 0).atZone(Specs.ZONE).toInstant());
                snapshotRepository.save(snap);
                count("surf_condition_snapshots");
            }
        }
    }

    // ======================================================================================= schools

    private void seedSchools() {
        int instructorCursor = 0;
        int index = 0;
        for (DemoSeedData.School s : DemoSeedData.SCHOOLS) {
            Instant createdAt = switch (s.status()) {
                case PENDING -> daysAgo(2 + index % 5);
                case REJECTED -> daysAgo(48);
                case SUSPENDED -> daysAgo(420);
                default -> daysAgo(240 + rnd.nextInt(800));
            };
            String[] contact = s.contactPerson().split(" ", 2);
            User owner = upsertUser(s.emailUser() + "@aquaventure.lk", contact[0], contact[1], Role.SCHOOL_ADMIN,
                    SCHOOL_PASSWORD, s.phone(), "Sri Lanka", UserStatus.ACTIVE, null, createdAt,
                    avatar(s.contactPerson(), index + 3));

            SurfSchool school = schoolRepository.findByNameIgnoreCase(s.name()).orElseGet(SurfSchool::new);
            if (school.getId() == null) {
                count("surf_schools");
            }
            SurfLocation spot = spots.get(s.spotSlug());
            school.setOwner(owner);
            school.setName(s.name());
            school.setDescription(s.description());
            school.setAddress(s.address());
            school.setContactPhone(s.phone());
            school.setContactEmail(s.emailUser() + "@aquaventure.lk");
            school.setContactPersonName(s.contactPerson());
            school.setBusinessRegistrationNumber("PV-" + (204511 + index * 137));
            school.setCategory(s.category());
            school.setRegion(spot.getRegion());
            school.setLocations(new HashSet<>(List.of(spot)));
            school.setOpeningTime(LocalTime.parse(s.open()));
            school.setClosingTime(LocalTime.parse(s.close()));
            boolean socials = s.socials();
            school.setInstagramUrl(socials ? "https://instagram.com/" + s.slug().replace("-", "") : null);
            school.setFacebookUrl(socials && index % 3 != 1 ? "https://facebook.com/" + s.slug() : null);
            school.setWebsiteUrl(socials && index % 2 == 0 ? "https://" + s.slug() + ".lk" : null);
            school.setLogoUrl(image("schools", s.slug() + "-logo", s.name()));
            school.setCoverImageUrl(image("schools", s.slug() + "-cover", s.name()));
            school.setStatus(s.status());
            school.setRejectionReason(s.statusReason());
            school.setDeletedAt(null);
            boolean wasApproved = s.status() == SchoolStatus.APPROVED || s.status() == SchoolStatus.SUSPENDED;
            school.setApprovedAt(wasApproved ? createdAt.plus(2, ChronoUnit.DAYS) : null);
            school.setApprovedBy(wasApproved ? admins.get(index % 2) : null);
            school = schoolRepository.save(school);
            schools.put(s.slug(), school);
            jdbc.update("UPDATE surf_schools SET created_at = ? WHERE id = ?", ts(createdAt), school.getId());
            schoolCreatedAt.put(school.getId(), createdAt);
            schoolHistory(school, s, createdAt);

            List<Instructor> instructors = new ArrayList<>();
            for (int i = 0; i < s.instructorCount(); i++) {
                String name = i == 0 ? s.contactPerson()
                        : DemoSeedData.INSTRUCTOR_NAMES[(11 + instructorCursor++) % DemoSeedData.INSTRUCTOR_NAMES.length];
                InstructorStatus status = i == s.instructorCount() - 1 && s.instructorCount() >= 5
                        ? (index % 2 == 0 ? InstructorStatus.ON_LEAVE : InstructorStatus.INACTIVE) : InstructorStatus.ACTIVE;
                instructors.add(upsertInstructor(school, name, i, status));
            }
            instructorsBySchool.put(school.getId(), instructors);

            List<Lesson> lessons = new ArrayList<>();
            for (int k = 0; k < s.lessonKinds().length; k++) {
                lessons.add(upsertLesson(school, s, DemoSeedData.LESSON_KINDS.get(s.lessonKinds()[k]), spot));
            }
            lessonsBySchool.put(school.getId(), lessons);

            if (s.status() == SchoolStatus.APPROVED || s.status() == SchoolStatus.SUSPENDED) {
                int gearCount = 6 + rnd.nextInt(5);
                List<DemoSeedData.Gear> gear = new ArrayList<>(DemoSeedData.GEAR);
                java.util.Collections.shuffle(gear, rnd);
                for (int g = 0; g < Math.min(gearCount, gear.size()); g++) {
                    upsertEquipment(school, gear.get(g));
                }
            }
            index++;
        }
    }

    private void schoolHistory(SurfSchool school, DemoSeedData.School s, Instant createdAt) {
        jdbc.update("DELETE FROM school_activity_logs WHERE school_id = ?", school.getId());
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{school.getId(), "CREATED", school.getOwner().getId(), "School registered", ts(createdAt)});
        Long adminId = admins.get(0).getId();
        switch (s.status()) {
            case APPROVED -> {
                rows.add(new Object[]{school.getId(), "APPROVED", adminId, null, ts(createdAt.plus(2, ChronoUnit.DAYS))});
                rows.add(new Object[]{school.getId(), "UPDATED", school.getOwner().getId(), "Profile and operating hours updated",
                        ts(createdAt.plus(30, ChronoUnit.DAYS))});
            }
            case REJECTED -> rows.add(new Object[]{school.getId(), "REJECTED", admins.get(1).getId(), s.statusReason(),
                    ts(createdAt.plus(3, ChronoUnit.DAYS))});
            case SUSPENDED -> {
                rows.add(new Object[]{school.getId(), "APPROVED", adminId, null, ts(createdAt.plus(2, ChronoUnit.DAYS))});
                rows.add(new Object[]{school.getId(), "SUSPENDED", admins.get(1).getId(), s.statusReason(), ts(daysAgo(18))});
            }
            default -> {
            }
        }
        jdbc.batchUpdate("INSERT INTO school_activity_logs (school_id, action, performed_by_user_id, note, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, now())", rows);
        count("school_activity_logs", rows.size());
    }

    private Instructor upsertInstructor(SurfSchool school, String name, int i, InstructorStatus status) {
        Instructor ins = instructorRepository.findAll(Specs.<Instructor>eq("school.id", school.getId()).and(Specs.eq("name", name)))
                .stream().findFirst().orElseGet(Instructor::new);
        if (ins.getId() == null) {
            count("instructors");
        }
        boolean local = !name.matches("^(Jake|Lena|Lucas|Sofia|Mia|Noah|Emma|Ben|Chloe|Max|Hannah|Oliver|Tom|Lisa|Ethan|Sarah) .*");
        int years = i == 0 ? 8 + rnd.nextInt(5) : 1 + rnd.nextInt(11);
        ins.setSchool(school);
        ins.setName(name);
        ins.setPhone(local ? "+94 7" + rnd.nextInt(8) + " " + (100 + rnd.nextInt(900)) + " " + (1000 + rnd.nextInt(9000))
                : "+94 76 " + (100 + rnd.nextInt(900)) + " " + (1000 + rnd.nextInt(9000)));
        ins.setEmail(name.toLowerCase().replace(" ", ".") + "@" + school.getContactEmail().split("@")[0] + ".lk");
        ins.setExperienceYears(years);
        Set<SkillLevel> levels = new HashSet<>(List.of(SkillLevel.BEGINNER));
        if (years >= 3) {
            levels.add(SkillLevel.INTERMEDIATE);
        }
        if (years >= 6) {
            levels.add(SkillLevel.ADVANCED);
        }
        ins.setSkillLevelsTaught(levels);
        String[] langs = local ? DemoSeedData.LANGUAGE_SETS[rnd.nextInt(3)] : DemoSeedData.LANGUAGE_SETS[3 + rnd.nextInt(5)];
        ins.setLanguages(new ArrayList<>(List.of(langs)));
        ins.setCertifications(new ArrayList<>(List.of(DemoSeedData.CERTIFICATIONS[rnd.nextInt(DemoSeedData.CERTIFICATIONS.length)])));
        ins.setBio(years >= 8 ? "Head coach with " + years + " years in the water and a passion for teaching first waves."
                : years >= 4 ? "Friendly coach who loves helping surfers move from white water to green waves."
                : "Young local ripper and qualified lifeguard.");
        ins.setPhotoUrl(image("instructors", "instructor-" + String.format("%02d", 1 + Math.floorMod(name.hashCode(), 20)), name, true));
        ins.setStatus(status);
        return instructorRepository.save(ins);
    }

    private Lesson upsertLesson(SurfSchool school, DemoSeedData.School s, DemoSeedData.LessonKind kind, SurfLocation spot) {
        Lesson lesson = lessonRepository.findAll(Specs.<Lesson>eq("school.id", school.getId()).and(Specs.eq("title", kind.title())))
                .stream().findFirst().orElseGet(Lesson::new);
        if (lesson.getId() == null) {
            count("lessons");
        }
        SkillLevel level = kind.level();
        int price = kind.price();
        if ("PR".equals(kind.code())) {
            boolean beginnerSpot = spot.getSkillLevels().contains(SkillLevel.BEGINNER) && !"arugam-bay".equals(s.spotSlug());
            level = beginnerSpot ? SkillLevel.BEGINNER : SkillLevel.INTERMEDIATE;
            price = 9000 + 500 * Math.floorMod(s.slug().hashCode(), 7);
            if ("arugam-bay-surf-school".equals(s.slug())) {
                price = 10000;
            }
        } else if ("SC".equals(kind.code())) {
            price = 35000 + 1000 * Math.floorMod(s.slug().hashCode(), 8);
        } else if (!"BG".equals(kind.code())) {
            price = kind.price() + 250 * Math.floorMod(s.slug().hashCode(), 5);
        }
        lesson.setSchool(school);
        lesson.setTitle(kind.title());
        lesson.setDescription(kind.description());
        lesson.setLessonType(kind.type());
        lesson.setSkillLevel(level);
        lesson.setDurationMinutes(kind.minutes());
        lesson.setPrice(BigDecimal.valueOf(price));
        lesson.setCurrency(Currency.LKR);
        lesson.setMaxParticipants(kind.max());
        lesson.setIncludesEquipment(true);
        lesson.setLocation(spot);
        boolean inactive = ("hikkaduwa-wave-riders".equals(s.slug()) && "AD".equals(kind.code()))
                || ("surf-vibes-school".equals(s.slug()) && "TR".equals(kind.code()));
        lesson.setActive(!inactive);
        lesson.setImageUrl(image("lessons", kind.image(), kind.title()));
        return lessonRepository.save(lesson);
    }

    private void upsertEquipment(SurfSchool school, DemoSeedData.Gear gear) {
        Equipment e = equipmentRepository.findAll(Specs.<Equipment>eq("school.id", school.getId()).and(Specs.eq("name", gear.name())))
                .stream().findFirst().orElseGet(Equipment::new);
        if (e.getId() == null) {
            count("equipment");
        }
        int qty = gear.type() == EquipmentType.PADDLE || gear.type() == EquipmentType.SAFETY ? 2 + rnd.nextInt(4) : 4 + rnd.nextInt(17);
        int roll = rnd.nextInt(20);
        EquipmentStatus status = roll < 13 ? EquipmentStatus.AVAILABLE : roll < 17 ? EquipmentStatus.IN_USE : EquipmentStatus.MAINTENANCE;
        e.setSchool(school);
        e.setName(gear.name());
        e.setType(gear.type());
        e.setTotalQuantity(qty);
        e.setAvailableQuantity(status == EquipmentStatus.AVAILABLE ? qty - rnd.nextInt(Math.max(1, qty / 3))
                : status == EquipmentStatus.IN_USE ? rnd.nextInt(Math.max(1, qty / 2)) : 0);
        e.setCondition(status == EquipmentStatus.MAINTENANCE ? "Needs repair" : gear.condition());
        e.setDescription(gear.description());
        e.setImageUrl(image("equipment", gear.image(), gear.name()));
        e.setRentalPricePerHour(BigDecimal.valueOf(gear.type() == EquipmentType.OTHER ? 0 : 500 + 250 * rnd.nextInt(4)));
        e.setRentalPricePerDay(BigDecimal.valueOf(gear.type() == EquipmentType.OTHER ? 300 : 2000 + 500 * rnd.nextInt(4)));
        e.setStatus(status);
        equipmentRepository.save(e);
    }

    // ======================================================================================= slots & bookings

    private static final LocalTime[] WINDOWS = {LocalTime.of(6, 0), LocalTime.of(15, 30)};

    /** instructorId|startInstant → true when the instructor is busy at that window. */
    private final Set<String> busy = new HashSet<>();
    private final Map<Long, List<LessonSlot>> slotsByLesson = new HashMap<>();

    private List<SurfSchool> bookableSchools() {
        return schools.values().stream().filter(s -> s.getStatus() == SchoolStatus.APPROVED).toList();
    }

    private List<Instructor> activeInstructors(SurfSchool school) {
        return instructorsBySchool.getOrDefault(school.getId(), List.of()).stream()
                .filter(i -> i.getStatus() == InstructorStatus.ACTIVE).toList();
    }

    private LessonSlot createSlot(Lesson lesson, LocalDate date, int window, Instructor preferred) {
        Instant start = date.atTime(WINDOWS[window]).atZone(Specs.ZONE).toInstant();
        Instructor instructor = null;
        List<Instructor> candidates = new ArrayList<>(activeInstructors(lesson.getSchool()));
        if (preferred != null) {
            candidates.add(0, preferred);
        }
        for (Instructor c : candidates) {
            if (!busy.contains(c.getId() + "|" + start)) {
                instructor = c;
                break;
            }
        }
        if (instructor == null) {
            return null;
        }
        busy.add(instructor.getId() + "|" + start);
        LessonSlot slot = new LessonSlot();
        slot.setLesson(lesson);
        slot.setInstructor(instructor);
        slot.setLocation(lesson.getLocation());
        slot.setStartTime(start);
        slot.setEndTime(start.plus(Math.min(lesson.getDurationMinutes(), 120), ChronoUnit.MINUTES));
        slot.setCapacity(lesson.getMaxParticipants());
        slot.setStatus(LessonSlotStatus.OPEN);
        slot = slotRepository.save(slot);
        slotsByLesson.computeIfAbsent(lesson.getId(), k -> new ArrayList<>()).add(slot);
        count("lesson_slots");
        return slot;
    }

    private void generateSchedule() {
        for (SurfSchool school : bookableSchools()) {
            List<Lesson> lessons = lessonsBySchool.get(school.getId()).stream().filter(Lesson::isActive).toList();
            for (int d = -30; d <= 21; d++) {
                LocalDate date = today.plusDays(d);
                for (int w = 0; w < WINDOWS.length; w++) {
                    for (int li = 0; li < lessons.size(); li++) {
                        Lesson lesson = lessons.get(li);
                        boolean camp = lesson.getLessonType() == LessonType.SURF_CAMP;
                        // Each lesson runs roughly every fourth day, alternating morning and afternoon.
                        boolean scheduled = camp ? (w == 0 && date.getDayOfWeek() == DayOfWeek.MONDAY)
                                : Math.floorMod(li + d, 4) == 0 && Math.floorMod((li + d) / 4, 2) == w;
                        if (scheduled) {
                            // Rotate instructors across days so each lesson is taught by several coaches.
                            List<Instructor> staff = activeInstructors(school);
                            createSlot(lesson, date, w, staff.isEmpty() ? null : staff.get(Math.floorMod(d + li, staff.size())));
                        }
                    }
                }
            }
        }
    }

    private record Plan(User surfer, Lesson lesson, LocalDate date, BookingStatus status, int participants, String note,
                        String reason, Integer rating) {
    }

    private List<Booking> seedSlotsAndBookings() {
        generateSchedule();
        List<Plan> plans = new ArrayList<>(demoSurferPlans());
        List<SurfSchool> bookable = bookableSchools();
        int target = 250;
        int guard = 0;
        while (plans.size() < target && guard++ < 5000) {
            User surfer = surfers.get(1 + rnd.nextInt(surfers.size() - 1));
            SkillLevel level = profileRepository.findByUserId(surfer.getId()).map(SurferProfile::getSkillLevel).orElse(SkillLevel.BEGINNER);
            SurfSchool school = bookable.get(rnd.nextInt(bookable.size()));
            List<Lesson> options = lessonsBySchool.get(school.getId()).stream().filter(Lesson::isActive)
                    .filter(l -> l.getSkillLevel() == level || l.getSkillLevel() == SkillLevel.ALL_LEVELS
                            || (level == SkillLevel.BEGINNER && l.getLessonType() == LessonType.KIDS)).toList();
            if (options.isEmpty()) {
                continue;
            }
            Lesson lesson = options.get(rnd.nextInt(options.size()));
            boolean past = rnd.nextInt(100) < 72;
            // Half of the past bookings fall in the last 30 days so recent dashboards and occupancy look realistic.
            LocalDate date = past ? today.minusDays(rnd.nextBoolean() ? 1 + rnd.nextInt(30) : 31 + rnd.nextInt(150))
                    : today.plusDays(1 + rnd.nextInt(21));
            int roll = rnd.nextInt(100);
            boolean lastFewDays = past && !date.isBefore(today.minusDays(3));
            BookingStatus status = lastFewDays && roll < 60 ? BookingStatus.ACCEPTED // lesson happened, not yet marked completed
                    : past ? (roll < 78 ? BookingStatus.COMPLETED : roll < 88 ? BookingStatus.CANCELLED : BookingStatus.REJECTED)
                    : (roll < 55 ? BookingStatus.ACCEPTED : roll < 93 ? BookingStatus.PENDING : BookingStatus.CANCELLED);
            int participants = switch (lesson.getLessonType()) {
                case PRIVATE, SURF_CAMP -> 1;
                case SEMI_PRIVATE, KIDS -> 1 + rnd.nextInt(2);
                default -> rnd.nextInt(10) < 6 ? 1 : 2 + rnd.nextInt(2);
            };
            plans.add(new Plan(surfer, lesson, date, status, participants, rnd.nextInt(5) == 0 ? "First time in Sri Lanka – very excited!" : null,
                    null, null));
        }

        // Turn plans into bookings on concrete slots.
        record Draft(Plan plan, LessonSlot slot, Instant createdAt) {
        }
        List<Draft> drafts = new ArrayList<>();
        Map<Long, Integer> booked = new HashMap<>();
        Map<Long, Integer> requested = new HashMap<>();
        for (Plan p : plans) {
            LessonSlot slot = findSlot(p, booked, requested);
            if (slot == null) {
                continue;
            }
            boolean consumes = p.status() == BookingStatus.ACCEPTED || p.status() == BookingStatus.COMPLETED;
            if (consumes) {
                booked.merge(slot.getId(), p.participants(), Integer::sum);
            }
            requested.merge(slot.getId(), p.participants(), Integer::sum);
            Instant created = slot.getStartTime().minus(2 + rnd.nextInt(18), ChronoUnit.DAYS).minus(rnd.nextInt(12), ChronoUnit.HOURS);
            if (created.isAfter(now.minus(2, ChronoUnit.HOURS))) {
                created = now.minus(2 + rnd.nextInt(30), ChronoUnit.HOURS);
            }
            drafts.add(new Draft(p, slot, created));
        }
        drafts.sort(Comparator.comparing(Draft::createdAt));

        List<Booking> bookings = new ArrayList<>();
        List<Object[]> timestamps = new ArrayList<>();
        for (Draft d : drafts) {
            Plan p = d.plan();
            LessonSlot slot = d.slot();
            Booking b = new Booking();
            b.setSurfer(p.surfer());
            b.setSchool(p.lesson().getSchool());
            b.setLessonSlot(slot);
            b.setInstructor(slot.getInstructor());
            b.setParticipants(p.participants());
            b.setTotalPrice(p.lesson().getPrice().multiply(BigDecimal.valueOf(p.participants())));
            b.setCurrency(Currency.LKR);
            b.setSurferNote(p.note());
            b.setStatus(p.status());
            Instant responded = min(d.createdAt().plus(1 + rnd.nextInt(20), ChronoUnit.HOURS), now.minus(1, ChronoUnit.HOURS));
            switch (p.status()) {
                case ACCEPTED, COMPLETED -> b.setRespondedAt(responded);
                case REJECTED -> {
                    b.setRespondedAt(responded);
                    b.setSchoolResponseNote(p.reason() != null ? p.reason()
                            : rnd.nextBoolean() ? "Sorry, the conditions are too big for this lesson that day."
                            : "Instructor unavailable – please choose another slot.");
                }
                case CANCELLED -> {
                    Instant cancelled = min(slot.getStartTime().minus(2 + rnd.nextInt(3), ChronoUnit.DAYS), now.minus(3, ChronoUnit.HOURS));
                    if (cancelled.isBefore(d.createdAt())) {
                        cancelled = d.createdAt().plus(1, ChronoUnit.HOURS);
                    }
                    b.setCancelledAt(cancelled);
                    b.setCancellationReason(p.reason() != null ? p.reason()
                            : rnd.nextBoolean() ? "Change of travel plans." : "Feeling unwell.");
                }
                default -> {
                }
            }
            if (p.status() == BookingStatus.COMPLETED) {
                b.setCompletedAt(slot.getEndTime().plus(30, ChronoUnit.MINUTES));
            }
            b = bookingRepository.save(b);
            b.setBookingRef(BookingRules.formatRef(b.getId()));
            bookings.add(b);
            timestamps.add(new Object[]{ts(d.createdAt()), b.getId()});
            count("bookings");
        }
        bookingRepository.saveAll(bookings);
        bookingRepository.flush();
        jdbc.batchUpdate("UPDATE bookings SET created_at = ? WHERE id = ?", timestamps);
        for (int i = 0; i < bookings.size(); i++) {
            bookingCreatedAt.put(bookings.get(i).getId(), ((Timestamp) timestamps.get(i)[0]).toInstant());
        }

        // Keep slot capacity in sync with ACCEPTED + COMPLETED bookings.
        for (Map.Entry<Long, Integer> e : booked.entrySet()) {
            LessonSlot slot = slotRepository.findById(e.getKey()).orElseThrow();
            slot.setBookedCount(e.getValue());
            slot.setStatus(e.getValue() >= slot.getCapacity() ? LessonSlotStatus.FULL : LessonSlotStatus.OPEN);
            slotRepository.save(slot);
        }
        this.planRatings = new HashMap<>();
        for (int i = 0; i < drafts.size(); i++) {
            if (drafts.get(i).plan().rating() != null) {
                planRatings.put(bookings.get(i).getId(), drafts.get(i).plan().rating());
            }
        }
        return bookings;
    }

    private final Map<Long, Instant> bookingCreatedAt = new HashMap<>();
    private Map<Long, Integer> planRatings = new HashMap<>();

    private LessonSlot findSlot(Plan p, Map<Long, Integer> booked, Map<Long, Integer> requested) {
        boolean exactDate = p.surfer().getEmail().equals(DEMO_SURFER_EMAIL);
        List<LessonSlot> existing = slotsByLesson.getOrDefault(p.lesson().getId(), List.of());
        for (int offset = 0; offset <= (exactDate ? 0 : 4); offset++) {
            for (int sign : new int[]{1, -1}) {
                LocalDate date = p.date().plusDays((long) offset * sign);
                boolean future = date.isAfter(today);
                if (future != p.date().isAfter(today)) {
                    continue;
                }
                for (LessonSlot s : existing) {
                    if (!s.getStartTime().atZone(Specs.ZONE).toLocalDate().equals(date)) {
                        continue;
                    }
                    int used = booked.getOrDefault(s.getId(), 0);
                    if (used + p.participants() <= s.getCapacity()) {
                        return s;
                    }
                }
            }
        }
        if (exactDate || p.date().isBefore(today.minusDays(30)) || existing.isEmpty()) {
            // Older history: create a slot for that day if an instructor is free.
            for (int w = 0; w < WINDOWS.length; w++) {
                LessonSlot slot = createSlot(p.lesson(), p.date(), exactDate ? w : (w + rnd.nextInt(2)) % 2, null);
                if (slot != null) {
                    return slot;
                }
            }
        }
        return null;
    }

    /** The demo surfer's curated history (8 completed, 1 accepted, 1 pending, 1 cancelled, 1 rejected). */
    private List<Plan> demoSurferPlans() {
        User amal = surfers.get(0);
        Lesson abPrivate = lesson("arugam-bay-surf-school", "Private Surf Lesson");
        Lesson abIntermediate = lesson("arugam-bay-surf-school", "Intermediate Surf Lesson");
        Lesson bwIntermediate = lesson("bluewave-surf-school", "Intermediate Surf Lesson");
        Lesson bwPrivate = lesson("bluewave-surf-school", "Private Surf Lesson");
        Lesson pfIntermediate = lesson("peanut-farm-surf-camp", "Intermediate Surf Lesson");
        Lesson pfTraining = lesson("peanut-farm-surf-camp", "Surf Training Session");
        Lesson wpIntermediate = lesson("whisky-point-surf-co", "Intermediate Surf Lesson");
        List<Plan> plans = new ArrayList<>();
        int[][] completed = {{170, 0, 5}, {140, 1, 4}, {110, 2, 5}, {80, 3, 4}, {40, 4, 5}, {33, 5, 0}, {26, 0, 5}, {12, 6, 0}};
        Lesson[] rotation = {abPrivate, bwIntermediate, pfIntermediate, abIntermediate, bwPrivate, pfTraining, wpIntermediate};
        for (int[] c : completed) {
            plans.add(new Plan(amal, rotation[c[1]], today.minusDays(c[0]), BookingStatus.COMPLETED, 1, null, null,
                    c[2] == 0 ? null : c[2]));
        }
        plans.add(new Plan(amal, abPrivate, today.plusDays(5), BookingStatus.ACCEPTED, 1, "Would love to work on my cutbacks.", null, null));
        plans.add(new Plan(amal, bwIntermediate, today.plusDays(9), BookingStatus.PENDING, 1, null, null, null));
        plans.add(new Plan(amal, pfIntermediate, today.minusDays(55), BookingStatus.CANCELLED, 1, null, "Flight to Ampara was cancelled.", null));
        plans.add(new Plan(amal, wpIntermediate, today.minusDays(20), BookingStatus.REJECTED, 1, null,
                "Sorry Amal, the session is fully booked by a group – please pick another day.", null));
        return plans;
    }

    private Lesson lesson(String schoolSlug, String title) {
        return lessonsBySchool.get(schools.get(schoolSlug).getId()).stream()
                .filter(l -> l.getTitle().equals(title)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing seed lesson " + title + " at " + schoolSlug));
    }

    // ======================================================================================= reviews & reports

    private void seedReviews(List<Booking> bookings) {
        List<Object[]> stamps = new ArrayList<>();
        for (Booking b : bookings) {
            if (b.getStatus() != BookingStatus.COMPLETED) {
                continue;
            }
            boolean demo = b.getSurfer().getEmail().equals(DEMO_SURFER_EMAIL);
            Integer rating = planRatings.get(b.getId());
            if (demo ? rating == null : rnd.nextInt(100) >= 70) {
                continue;
            }
            if (rating == null) {
                int roll = rnd.nextInt(100);
                rating = roll < 50 ? 5 : roll < 82 ? 4 : roll < 94 ? 3 : 2;
            }
            Review r = new Review();
            r.setBooking(b);
            r.setSurfer(b.getSurfer());
            r.setSchool(b.getSchool());
            r.setLesson(b.getLessonSlot().getLesson());
            r.setInstructor(b.getInstructor());
            r.setRating(rating);
            r.setComment(rating >= 4 ? DemoSeedData.REVIEW_GOOD[rnd.nextInt(DemoSeedData.REVIEW_GOOD.length)]
                    : DemoSeedData.REVIEW_MIXED[rnd.nextInt(DemoSeedData.REVIEW_MIXED.length)]);
            r = reviewRepository.save(r);
            stamps.add(new Object[]{ts(min(b.getCompletedAt().plus(2 + rnd.nextInt(40), ChronoUnit.HOURS), now)), r.getId()});
            count("reviews");
        }
        reviewRepository.flush();
        jdbc.batchUpdate("UPDATE reviews SET created_at = ? WHERE id = ?", stamps);
    }

    private void seedReports() {
        List<Review> lowReviews = reviewRepository.findAll().stream().filter(r -> r.getRating() <= 3).limit(2).toList();
        User blocked = surfers.get(37);
        Object[][] reports = {
                {surfers.get(3), ReportTargetType.SCHOOL, schools.get("ocean-breeze-surf-camp").getId(),
                        "No lifeguard on the beach during the kids session.", ReportStatus.RESOLVED, "School suspended pending review.", 22},
                {surfers.get(12), ReportTargetType.USER, blocked.getId(),
                        "Sent rude messages to the instructor after the lesson.", ReportStatus.RESOLVED, "User blocked.", 15},
                {surfers.get(8), ReportTargetType.SCHOOL, schools.get("surf-lanka-tours").getId(),
                        "Advertising lessons on social media without being approved.", ReportStatus.OPEN, null, 4},
                {schools.get("mirissa-surf-club").getOwner(), ReportTargetType.REVIEW,
                        lowReviews.isEmpty() ? 1L : lowReviews.get(0).getId(),
                        "This review mentions a lesson that never happened.", ReportStatus.DISMISSED, "Booking verified as completed.", 9},
                {surfers.get(20), ReportTargetType.REVIEW, lowReviews.size() > 1 ? lowReviews.get(1).getId() : 1L,
                        "Review contains personal information about an instructor.", ReportStatus.OPEN, null, 2}};
        for (Object[] row : reports) {
            Report r = new Report();
            r.setReporter((User) row[0]);
            r.setTargetType((ReportTargetType) row[1]);
            r.setTargetId((Long) row[2]);
            r.setReason((String) row[3]);
            r.setStatus((ReportStatus) row[4]);
            r.setResolutionNote((String) row[5]);
            r = reportRepository.save(r);
            reportRepository.flush();
            jdbc.update("UPDATE reports SET created_at = ? WHERE id = ?", ts(daysAgo((Integer) row[6])), r.getId());
            count("reports");
        }
    }

    // ======================================================================================= progress & achievements

    private void seedProgressAndAchievements(List<Booking> bookings) {
        Map<Long, List<Booking>> completedBySurfer = new HashMap<>();
        for (Booking b : bookings) {
            if (b.getStatus() == BookingStatus.COMPLETED) {
                completedBySurfer.computeIfAbsent(b.getSurfer().getId(), k -> new ArrayList<>()).add(b);
            }
        }
        int climbers = 0;
        for (User surfer : surfers) {
            SurferProfile profile = profileRepository.findByUserId(surfer.getId()).orElseThrow();
            List<Booking> done = completedBySurfer.getOrDefault(surfer.getId(), new ArrayList<>());
            done.sort(Comparator.comparing(b -> b.getLessonSlot().getStartTime()));
            Instant start = done.isEmpty() ? userCreatedAt.get(surfer.getId())
                    : min(userCreatedAt.get(surfer.getId()), done.get(0).getLessonSlot().getStartTime().minus(5, ChronoUnit.DAYS));
            if (surfer.getEmail().equals(DEMO_SURFER_EMAIL)) {
                int[] percents = {20, 26, 33, 40, 46, 53, 60, 66, 70};
                progress(surfer, SkillLevel.INTERMEDIATE, percents[0], start, "Started tracking progress");
                for (int i = 0; i < done.size() && i + 1 < percents.length; i++) {
                    progress(surfer, SkillLevel.INTERMEDIATE, percents[i + 1], done.get(i).getCompletedAt(),
                            "Completed " + done.get(i).getLessonSlot().getLesson().getTitle());
                }
                continue;
            }
            SkillLevel level = profile.getSkillLevel();
            int percent = rnd.nextInt(30);
            // A few intermediates are shown climbing up from Beginner (they earn Progress Star).
            if (level == SkillLevel.INTERMEDIATE && done.size() >= 3 && climbers < 5) {
                level = SkillLevel.BEGINNER;
                percent = 75 + rnd.nextInt(10);
                climbers++;
            }
            progress(surfer, level, percent, start, "Started tracking progress");
            for (Booking b : done) {
                percent += progressTrackerService.stepFor(level);
                String note = "Completed " + b.getLessonSlot().getLesson().getTitle();
                if (percent >= 100 && ProgressTrackerService.nextLevel(level) != null) {
                    progress(surfer, level, 100, b.getCompletedAt(), note);
                    level = ProgressTrackerService.nextLevel(level);
                    percent = 0;
                    progress(surfer, level, 0, b.getCompletedAt().plus(1, ChronoUnit.MINUTES),
                            "Moved up to " + ProgressTrackerService.pretty(level));
                } else {
                    progress(surfer, level, Math.min(100, percent), b.getCompletedAt(), note);
                }
            }
            profile.setSkillLevel(level);
            profileRepository.save(profile);
        }
        skillProgressRepository.flush();
        for (User surfer : surfers) {
            progressTrackerService.evaluateAchievements(surfer.getId());
        }
        surferAchievementRepository.flush();
        count("surfer_achievements", (int) surferAchievementRepository.count());
        // Achievement activity entries get the date the achievement was earned.
        jdbc.update("UPDATE activity_logs a SET created_at = sa.earned_at FROM surfer_achievements sa "
                + "WHERE a.type = 'ACHIEVEMENT_EARNED' AND sa.surfer_user_id = a.surfer_user_id AND sa.achievement_id = a.entity_id");
    }

    private void progress(User surfer, SkillLevel level, int percent, Instant at, String note) {
        SkillProgress row = new SkillProgress();
        row.setSurfer(surfer);
        row.setSkillLevel(level);
        row.setProgressPercent(percent);
        row.setRecordedAt(at);
        row.setNote(note);
        skillProgressRepository.save(row);
        count("skill_progress");
    }

    // ======================================================================================= activity & notifications

    private void seedActivity(List<Booking> bookings) {
        List<Object[]> rows = new ArrayList<>();
        for (Booking b : bookings) {
            User s = b.getSurfer();
            String name = s.getFirstname() + " " + s.getLastname();
            String title = b.getLessonSlot().getLesson().getTitle();
            Long schoolId = b.getSchool().getId();
            Long ownerId = b.getSchool().getOwner().getId();
            rows.add(activity(s.getId(), "SURFER", schoolId, s.getId(), "BOOKING_CREATED",
                    "New booking " + b.getBookingRef() + " from " + name + " for \"" + title + "\"", b.getId(),
                    bookingCreatedAt.get(b.getId())));
            if (b.getRespondedAt() != null) {
                String verb = b.getStatus() == BookingStatus.REJECTED ? "rejected" : "accepted";
                rows.add(activity(ownerId, "SCHOOL_ADMIN", schoolId, s.getId(), "BOOKING_STATUS_CHANGED",
                        "Booking " + b.getBookingRef() + " for \"" + title + "\" " + verb, b.getId(), b.getRespondedAt()));
            }
            if (b.getCancelledAt() != null) {
                rows.add(activity(s.getId(), "SURFER", schoolId, s.getId(), "BOOKING_CANCELLED",
                        "Booking " + b.getBookingRef() + " was cancelled by " + name, b.getId(), b.getCancelledAt()));
            }
            if (b.getCompletedAt() != null && b.getCompletedAt().isBefore(now)) {
                rows.add(activity(ownerId, "SCHOOL_ADMIN", null, s.getId(), "BOOKING_COMPLETED",
                        "Completed \"" + title + "\" with " + b.getSchool().getName(), b.getId(), b.getCompletedAt()));
                rows.add(activity(ownerId, "SCHOOL_ADMIN", schoolId, null, "BOOKING_STATUS_CHANGED",
                        "Booking " + b.getBookingRef() + " for \"" + title + "\" marked completed", b.getId(), b.getCompletedAt()));
            }
        }
        for (SurfSchool school : schools.values()) {
            Instant base = school.getApprovedAt() != null ? school.getApprovedAt() : schoolCreatedAt.get(school.getId());
            if (base == null) {
                continue;
            }
            Long ownerId = school.getOwner().getId();
            int i = 0;
            for (Instructor ins : instructorsBySchool.getOrDefault(school.getId(), List.of())) {
                rows.add(activity(ownerId, "SCHOOL_ADMIN", school.getId(), null, "INSTRUCTOR_ADDED",
                        "Instructor " + ins.getName() + " joined the team", ins.getId(), base.plus(1 + i++, ChronoUnit.DAYS)));
            }
            for (Lesson l : lessonsBySchool.getOrDefault(school.getId(), List.of())) {
                rows.add(activity(ownerId, "SCHOOL_ADMIN", school.getId(), null, "LESSON_CREATED",
                        "New lesson \"" + l.getTitle() + "\" added", l.getId(), base.plus(2 + i++, ChronoUnit.DAYS)));
            }
            List<Lesson> lessons = lessonsBySchool.getOrDefault(school.getId(), List.of());
            if (!lessons.isEmpty() && school.getStatus() == SchoolStatus.APPROVED) {
                rows.add(activity(ownerId, "SCHOOL_ADMIN", school.getId(), null, "LESSON_UPDATED",
                        "Lesson \"" + lessons.get(0).getTitle() + "\" updated", lessons.get(0).getId(), daysAgo(3)));
                List<Instructor> ins = instructorsBySchool.get(school.getId());
                rows.add(activity(ownerId, "SCHOOL_ADMIN", school.getId(), null, "INSTRUCTOR_UPDATED",
                        "Instructor " + ins.get(ins.size() - 1).getName() + " updated", ins.get(ins.size() - 1).getId(),
                        now.minus(26, ChronoUnit.HOURS)));
            }
        }
        for (User s : surfers) {
            Instant reg = userCreatedAt.get(s.getId());
            boolean demo = s.getEmail().equals(DEMO_SURFER_EMAIL);
            rows.add(activity(s.getId(), "SURFER", null, s.getId(), "PROFILE_UPDATED", "Profile updated", s.getId(),
                    demo ? daysAgo(2) : min(reg.plus(1, ChronoUnit.DAYS), now)));
        }
        rows.removeIf(r -> ((Timestamp) r[7]).toInstant().isAfter(now));
        jdbc.batchUpdate("INSERT INTO activity_logs (actor_user_id, role, school_id, surfer_user_id, type, message, entity_id, "
                + "created_at, updated_at, entity_type) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), ?)", rows);
        count("activity_logs", rows.size());
    }

    private Object[] activity(Long actor, String role, Long schoolId, Long surferId, String type, String message, Long entityId,
                              Instant at) {
        String entityType = type.startsWith("BOOKING") ? "BOOKING" : type.startsWith("LESSON") ? "LESSON"
                : type.startsWith("INSTRUCTOR") ? "INSTRUCTOR" : "SURFER";
        return new Object[]{actor, role, schoolId, surferId, type, message, entityId, ts(at), entityType};
    }

    private void seedNotifications(List<Booking> bookings) {
        List<Object[]> rows = new ArrayList<>();
        for (Booking b : bookings) {
            String title = b.getLessonSlot().getLesson().getTitle();
            boolean future = b.getLessonSlot().getStartTime().isAfter(now);
            if (b.getStatus() == BookingStatus.PENDING) {
                rows.add(new Object[]{b.getSchool().getOwner().getId(), "BOOKING_CREATED",
                        "New booking request for \"" + title + "\" from " + b.getSurfer().getFirstname(), false,
                        ts(bookingCreatedAt.get(b.getId()))});
            } else if (b.getStatus() == BookingStatus.ACCEPTED && future) {
                rows.add(new Object[]{b.getSurfer().getId(), "BOOKING_ACCEPTED",
                        "Your booking for \"" + title + "\" has been accepted", rnd.nextBoolean(), ts(b.getRespondedAt())});
            } else if (b.getStatus() == BookingStatus.REJECTED && b.getRespondedAt().isAfter(daysAgo(30))) {
                rows.add(new Object[]{b.getSurfer().getId(), "BOOKING_REJECTED",
                        "Your booking for \"" + title + "\" was rejected", true, ts(b.getRespondedAt())});
            }
        }
        jdbc.batchUpdate("INSERT INTO notifications (recipient_user_id, type, message, is_read, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, now())", rows);
        count("notifications", rows.size());
    }

    /** Registration dates must precede each surfer's first booking. */
    private void fixRegistrationDates(List<Booking> bookings) {
        Map<Long, Instant> first = new HashMap<>();
        for (Booking b : bookings) {
            first.merge(b.getSurfer().getId(), bookingCreatedAt.get(b.getId()), (a, c) -> a.isBefore(c) ? a : c);
        }
        List<Object[]> rows = new ArrayList<>();
        for (Map.Entry<Long, Instant> e : userCreatedAt.entrySet()) {
            Instant reg = e.getValue();
            Instant firstBooking = first.get(e.getKey());
            if (firstBooking != null && firstBooking.isBefore(reg.plus(1, ChronoUnit.DAYS))) {
                reg = firstBooking.minus(3 + rnd.nextInt(20), ChronoUnit.DAYS);
            }
            rows.add(new Object[]{ts(reg), ts(reg.plus(Duration.ofDays(1))), e.getKey()});
        }
        jdbc.batchUpdate("UPDATE users SET created_at = ?, last_login_at = ? WHERE id = ?", rows);
        jdbc.update("UPDATE users SET last_login_at = now() - interval '3 hours' WHERE email IN (?, ?, ?)",
                DEMO_SURFER_EMAIL, "admin@aquaventure.lk", "arugambay@aquaventure.lk");
    }

    // ======================================================================================= images

    private final Map<String, List<Path>> assetIndex = new HashMap<>();

    private void listAssets() {
        if (!Files.isDirectory(assetsDir)) {
            log.warn("Seed assets folder {} not found – every image will be a generated placeholder.", assetsDir);
            return;
        }
        try (var folders = Files.list(assetsDir)) {
            for (Path folder : folders.filter(Files::isDirectory).toList()) {
                try (var files = Files.list(folder)) {
                    List<Path> list = files.filter(Files::isRegularFile).sorted().toList();
                    assetIndex.put(folder.getFileName().toString(), list);
                    log.info("  seed-assets/{}: {} files", folder.getFileName(), list.size());
                }
            }
        } catch (IOException e) {
            log.warn("Could not list seed assets: {}", e.getMessage());
        }
    }

    private String image(String folder, String baseName, String label) {
        return image(folder, baseName, label, false);
    }

    /**
     * Copies {@code seed-assets/<folder>/<baseName>.*} into the uploads folder and returns its public URL.
     * Missing files get a generated SVG placeholder (initials avatar for people) and a warning.
     */
    private String image(String folder, String baseName, String label, boolean person) {
        for (Path p : assetIndex.getOrDefault(folder, List.of())) {
            String file = p.getFileName().toString();
            int dot = file.lastIndexOf('.');
            if (dot > 0 && file.substring(0, dot).equalsIgnoreCase(baseName)) {
                return copy(p, folder, file);
            }
        }
        missingAssets.add(folder + "/" + baseName);
        return person ? initialsSvg(folder, baseName, label) : placeholderSvg(folder, baseName, label);
    }

    private String avatar(String name, int index) {
        List<Path> avatars = assetIndex.getOrDefault("avatars", List.of());
        if (!avatars.isEmpty()) {
            Path p = avatars.get(index % avatars.size());
            return copy(p, "avatars", p.getFileName().toString());
        }
        missingAssets.add("avatars/*");
        return initialsSvg("avatars", slug(name), name);
    }

    private String copy(Path source, String folder, String file) {
        Path target = uploadsDir.resolve("images/seed").resolve(folder).resolve(file);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not copy seed image " + source, e);
        }
        return "/uploads/images/seed/" + folder + "/" + file;
    }

    private String writeSvg(String folder, String name, String svg) {
        Path target = uploadsDir.resolve("images/seed").resolve(folder).resolve(name + ".svg");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, svg, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not write placeholder " + target, e);
        }
        return "/uploads/images/seed/" + folder + "/" + name + ".svg";
    }

    private String placeholderSvg(String folder, String baseName, String label) {
        String color = COLORS[Math.floorMod(baseName.hashCode(), COLORS.length)];
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" width="800" height="600" viewBox="0 0 800 600">
                <defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="%s"/><stop offset="1" stop-color="#0B1F3A"/></linearGradient></defs>
                <rect width="800" height="600" fill="url(#g)"/>
                <path d="M0 430 Q100 380 200 430 T400 430 T600 430 T800 430 V600 H0Z" fill="#ffffff" opacity=".18"/>
                <path d="M0 480 Q100 430 200 480 T400 480 T600 480 T800 480 V600 H0Z" fill="#ffffff" opacity=".25"/>
                <text x="400" y="300" font-family="Inter,Arial,sans-serif" font-size="40" font-weight="600" fill="#fff" text-anchor="middle">%s</text>
                </svg>""".formatted(color, escape(label));
        return writeSvg("placeholders", folder + "-" + slug(baseName), svg);
    }

    private String initialsSvg(String folder, String baseName, String name) {
        String[] parts = name.trim().split("\\s+");
        String initials = (parts[0].substring(0, 1) + (parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "")).toUpperCase();
        String color = COLORS[Math.floorMod(name.hashCode(), COLORS.length)];
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" width="256" height="256" viewBox="0 0 256 256">
                <rect width="256" height="256" fill="%s"/>
                <text x="128" y="128" dy=".35em" font-family="Inter,Arial,sans-serif" font-size="100" font-weight="600" fill="#fff" text-anchor="middle">%s</text>
                </svg>""".formatted(color, escape(initials));
        return writeSvg(folder, slug(baseName.startsWith("instructor-") ? name : baseName), svg);
    }

    // ======================================================================================= helpers

    private Instant daysAgo(int days) {
        return today.minusDays(days).atTime(9 + Math.floorMod(days * 7, 9), Math.floorMod(days * 13, 60))
                .atZone(Specs.ZONE).toInstant();
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private static Timestamp ts(Instant i) {
        return Timestamp.from(i);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private String phoneFor(String country) {
        Supplier<String> d = () -> String.valueOf(rnd.nextInt(10));
        return switch (country) {
            case "Sri Lanka" -> "+94 7" + rnd.nextInt(9) + " " + (100 + rnd.nextInt(900)) + " " + (1000 + rnd.nextInt(9000));
            case "United Kingdom" -> "+44 7700 " + (900000 + rnd.nextInt(99999));
            case "Germany" -> "+49 151 " + (10000000 + rnd.nextInt(89999999));
            case "Australia" -> "+61 4" + d.get() + d.get() + " " + (100 + rnd.nextInt(900)) + " " + (100 + rnd.nextInt(900));
            case "France" -> "+33 6 " + (10 + rnd.nextInt(89)) + " " + (10 + rnd.nextInt(89)) + " " + (10 + rnd.nextInt(89)) + " " + (10 + rnd.nextInt(89));
            case "India" -> "+91 98" + (10000000 + rnd.nextInt(89999999));
            case "Maldives" -> "+960 7" + (100000 + rnd.nextInt(899999));
            case "Russia" -> "+7 916 " + (100 + rnd.nextInt(900)) + " " + (1000 + rnd.nextInt(9000));
            default -> "+1 555 " + (100 + rnd.nextInt(900)) + " " + (1000 + rnd.nextInt(9000));
        };
    }

    private static String slug(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private void count(String table) {
        count(table, 1);
    }

    private void count(String table, int n) {
        created.merge(table, n, Integer::sum);
    }

    private void printSummary(long ms) {
        String[] tables = {"users", "surfer_profiles", "surf_locations", "surf_condition_snapshots", "surf_schools",
                "school_activity_logs", "instructors", "lessons", "lesson_slots", "equipment", "bookings", "reviews",
                "reports", "skill_progress", "surfer_achievements", "activity_logs", "notifications"};
        StringBuilder sb = new StringBuilder("\n\n================ AquaVenture seed summary (" + ms / 1000.0 + " s) ================\n");
        sb.append(String.format("%-28s %10s %10s%n", "table", "rows", "added now"));
        for (String t : tables) {
            Integer rows = jdbc.queryForObject("SELECT count(*) FROM " + t, Integer.class);
            sb.append(String.format("%-28s %10d %10d%n", t, rows, created.getOrDefault(t, 0)));
        }
        sb.append("\nBookings by status: ");
        jdbc.query("SELECT status, count(*) FROM bookings GROUP BY status ORDER BY status",
                rs -> {
                    sb.append(rs.getString(1)).append('=').append(rs.getLong(2)).append("  ");
                });
        sb.append("\n\nDemo accounts (see docs/DEMO_ACCOUNTS.md):\n");
        sb.append(String.format("  %-18s %-32s %s%n", "Platform admin", "admin@aquaventure.lk", ADMIN_PASSWORD));
        sb.append(String.format("  %-18s %-32s %s%n", "Community admin", "community@aquaventure.lk", ADMIN_PASSWORD));
        sb.append(String.format("  %-18s %-32s %s%n", "School admin", "arugambay@aquaventure.lk", SCHOOL_PASSWORD));
        sb.append(String.format("  %-18s %-32s %s%n", "Pending school", "eastcoast@aquaventure.lk", SCHOOL_PASSWORD));
        sb.append(String.format("  %-18s %-32s %s%n", "Demo surfer", DEMO_SURFER_EMAIL, SURFER_PASSWORD));
        sb.append(String.format("  %-18s %-32s %s%n", "Other surfers", "<first>.<last>@example.com", SURFER_PASSWORD));
        if (!missingAssets.isEmpty()) {
            sb.append("\nWARNING – these images were missing from seed-assets and got generated placeholders:\n  ")
                    .append(String.join(", ", missingAssets)).append('\n');
        }
        sb.append("=================================================================================\n");
        log.info(sb.toString());
    }
}
