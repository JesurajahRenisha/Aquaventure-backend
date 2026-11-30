package com.example.aquaventure.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.admin.AdminSchoolRowDto;
import com.example.aquaventure.dto.admin.UpsertSchoolRequest;
import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.SchoolAction;
import com.example.aquaventure.entity.SchoolCategory;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.DuplicateResourceException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SchoolActivityLogRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

/** Admin "Provider Management": list/search, add/edit, and activity history for surf schools. */
@Service
public class AdminSchoolService {

    private final SurfSchoolRepository surfSchoolRepository;
    private final SurfSchoolService surfSchoolService;
    private final SurfLocationService surfLocationService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReviewRepository reviewRepository;
    private final LessonRepository lessonRepository;
    private final BookingRepository bookingRepository;
    private final SchoolActivityLogRepository schoolActivityLogRepository;

    public AdminSchoolService(SurfSchoolRepository surfSchoolRepository, SurfSchoolService surfSchoolService,
                              SurfLocationService surfLocationService, UserRepository userRepository,
                              PasswordEncoder passwordEncoder, ReviewRepository reviewRepository,
                              LessonRepository lessonRepository, BookingRepository bookingRepository,
                              SchoolActivityLogRepository schoolActivityLogRepository) {
        this.surfSchoolRepository = surfSchoolRepository;
        this.surfSchoolService = surfSchoolService;
        this.surfLocationService = surfLocationService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.reviewRepository = reviewRepository;
        this.lessonRepository = lessonRepository;
        this.bookingRepository = bookingRepository;
        this.schoolActivityLogRepository = schoolActivityLogRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminSchoolRowDto> list(SchoolStatus status, String q, String region, Long locationId,
                                        SchoolCategory category, Pageable pageable) {
        Specification<SurfSchool> spec = Specs.<SurfSchool>isNull("deletedAt")
                .and(Specs.eq("status", status))
                .and(Specs.eq("category", category))
                .and(Specs.search(q, "name", "contactEmail", "contactPersonName"));
        if (region != null && !region.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("region")), region.toLowerCase()));
        }
        if (locationId != null) {
            spec = spec.and((root, query, cb) -> {
                query.distinct(true);
                return cb.equal(root.join("locations").get("id"), locationId);
            });
        }
        return surfSchoolRepository.findAll(spec, pageable).map(this::toRow);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("total", surfSchoolRepository.countByDeletedAtIsNull());
        for (SchoolStatus status : SchoolStatus.values()) {
            summary.put(status.name().toLowerCase(), surfSchoolRepository.countByStatusAndDeletedAtIsNull(status));
        }
        java.time.Instant monthStart = java.time.LocalDate.now(Specs.ZONE).withDayOfMonth(1).atStartOfDay(Specs.ZONE).toInstant();
        summary.put("newThisMonth", surfSchoolRepository.countByDeletedAtIsNull()
                - surfSchoolRepository.countByCreatedAtBeforeAndDeletedAtIsNull(monthStart));
        return summary;
    }

    @Transactional(readOnly = true)
    public AdminSchoolRowDto get(Long id) {
        return toRow(getOrThrow(id));
    }

    @Transactional
    public AdminSchoolRowDto create(UpsertSchoolRequest request, User admin) {
        User owner;
        if (request.existingOwnerId() != null) {
            owner = userRepository.findById(request.existingOwnerId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.existingOwnerId()));
            if (surfSchoolRepository.findByOwnerId(owner.getId()).isPresent()) {
                throw new ConflictException("OWNER_HAS_SCHOOL", "This user already manages a school");
            }
            if (owner.getRole() != Role.SCHOOL_ADMIN) {
                owner.setRole(Role.SCHOOL_ADMIN);
                userRepository.save(owner);
            }
        } else {
            if (request.ownerEmail() == null || request.ownerFirstname() == null || request.ownerPassword() == null) {
                throw new ConflictException("OWNER_REQUIRED",
                        "Provide an existing owner, or the new owner's first name, email and password");
            }
            String email = request.ownerEmail().trim().toLowerCase();
            if (userRepository.existsByEmail(email)) {
                throw new DuplicateResourceException("Email already registered");
            }
            owner = new User();
            owner.setFirstname(request.ownerFirstname().trim());
            owner.setLastname(request.ownerLastname() != null && !request.ownerLastname().isBlank()
                    ? request.ownerLastname().trim() : "Admin");
            owner.setEmail(email);
            owner.setPassword(passwordEncoder.encode(request.ownerPassword()));
            owner.setRole(Role.SCHOOL_ADMIN);
            owner.setPhone(request.contactPhone());
            owner = userRepository.save(owner);
        }
        SurfSchool school = new SurfSchool();
        school.setOwner(owner);
        apply(school, request);
        school.setStatus(SchoolStatus.PENDING);
        school = surfSchoolRepository.save(school);
        surfSchoolService.logAction(school, SchoolAction.CREATED, admin, "Added by an administrator");
        if (request.status() == null || request.status() == SchoolStatus.APPROVED) {
            surfSchoolService.approve(school.getId(), admin);
        }
        return toRow(school);
    }

    @Transactional
    public AdminSchoolRowDto update(Long id, UpsertSchoolRequest request, User admin) {
        SurfSchool school = getOrThrow(id);
        apply(school, request);
        school = surfSchoolRepository.save(school);
        surfSchoolService.logAction(school, SchoolAction.UPDATED, admin, "Details updated by an administrator");
        return toRow(school);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> activity(Long id) {
        getOrThrow(id);
        return schoolActivityLogRepository.findBySchoolIdOrderByCreatedAtDesc(id).stream()
                .map(log -> Summary.of("id", log.getId(), "action", log.getAction(), "note", log.getNote(),
                        "performedBy", log.getPerformedBy() != null
                                ? (log.getPerformedBy().getFirstname() + " " + log.getPerformedBy().getLastname()).trim()
                                : "System",
                        "performedByRole", log.getPerformedBy() != null ? log.getPerformedBy().getRole() : null,
                        "createdAt", log.getCreatedAt()))
                .toList();
    }

    private SurfSchool getOrThrow(Long id) {
        SurfSchool school = surfSchoolService.getByIdOrThrow(id);
        if (school.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Surf school not found: " + id);
        }
        return school;
    }

    private void apply(SurfSchool school, UpsertSchoolRequest r) {
        school.setName(r.name().trim());
        school.setCategory(r.category() != null ? r.category() : SchoolCategory.SURF_SCHOOL);
        school.setAddress(r.address());
        school.setDescription(r.description());
        school.setContactPersonName(r.contactPersonName());
        school.setContactPhone(r.contactPhone());
        school.setContactEmail(r.contactEmail());
        school.setBusinessRegistrationNumber(r.businessRegistrationNumber());
        if (r.logoUrl() != null) {
            school.setLogoUrl(r.logoUrl());
        }
        if (r.coverImageUrl() != null) {
            school.setCoverImageUrl(r.coverImageUrl());
        }
        school.setInstagramUrl(blankToNull(r.instagramUrl()));
        school.setFacebookUrl(blankToNull(r.facebookUrl()));
        school.setWebsiteUrl(blankToNull(r.websiteUrl()));
        school.setOpeningTime(r.openingTime());
        school.setClosingTime(r.closingTime());
        if (r.locationIds() != null) {
            List<SurfLocation> locations = r.locationIds().stream().map(surfLocationService::getByIdOrThrow).toList();
            school.setLocations(new HashSet<>(locations));
            if ((r.region() == null || r.region().isBlank()) && !locations.isEmpty()) {
                school.setRegion(locations.get(0).getRegion());
            }
        }
        if (r.region() != null && !r.region().isBlank()) {
            school.setRegion(r.region());
        }
    }

    AdminSchoolRowDto toRow(SurfSchool s) {
        User owner = s.getOwner();
        Double avg = reviewRepository.averageForSchool(s.getId());
        return new AdminSchoolRowDto(s.getId(), s.getName(), s.getLogoUrl(), s.getCoverImageUrl(), s.getCategory(),
                s.getRegion(), s.getLocations().stream().map(SurfLocation::getName).sorted().toList(),
                s.getLocations().stream().map(SurfLocation::getId).toList(), s.getAddress(), s.getDescription(),
                s.getContactPersonName(), s.getContactPhone(), s.getContactEmail(),
                owner != null ? owner.getId() : null,
                owner != null ? (owner.getFirstname() + " " + owner.getLastname()).trim() : null,
                owner != null ? owner.getEmail() : null, s.getBusinessRegistrationNumber(),
                s.getInstagramUrl(), s.getFacebookUrl(), s.getWebsiteUrl(), s.getOpeningTime(), s.getClosingTime(),
                s.getStatus(), s.getRejectionReason(), s.getApprovedAt(), s.getCreatedAt(),
                avg == null ? null : Math.round(avg * 10) / 10.0, reviewRepository.countForSchool(s.getId()),
                lessonRepository.count(Specs.<Lesson>eq("school.id", s.getId())), bookingRepository.countBySchoolId(s.getId()),
                SurfSchoolService.allowedActions(s.getStatus()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
