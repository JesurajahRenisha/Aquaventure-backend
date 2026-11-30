package com.example.aquaventure.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.admin.UpsertUserRequest;
import com.example.aquaventure.dto.admin.UserSummaryDto;
import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.SchoolAction;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.entity.UserStatus;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.DuplicateResourceException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.UserMapper;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class UserAdminService {

    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    private final UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private SurfSchoolRepository surfSchoolRepository;
    private SurfSchoolService surfSchoolService;

    public UserAdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Autowired(required = false)
    public void setCollaborators(PasswordEncoder passwordEncoder, SurfSchoolRepository surfSchoolRepository,
                                 SurfSchoolService surfSchoolService) {
        this.passwordEncoder = passwordEncoder;
        this.surfSchoolRepository = surfSchoolRepository;
        this.surfSchoolService = surfSchoolService;
    }

    public Page<UserSummaryDto> search(Role role, UserStatus status, String q, Pageable pageable) {
        return search(null, role, status, q, null, null, pageable);
    }

    /**
     * @param category ALL, SURFER, SCHOOL_ADMIN, or COMMUNITY (community + platform admins)
     */
    @Transactional(readOnly = true)
    public Page<UserSummaryDto> search(String category, Role role, UserStatus status, String q, LocalDate from,
                                       LocalDate to, Pageable pageable) {
        Specification<User> spec = Specs.<User>isNull("deletedAt")
                .and(categorySpec(category))
                .and(Specs.eq("role", role))
                .and(Specs.eq("status", status))
                .and(Specs.between("createdAt", from, to));
        if (q != null && !q.isBlank()) {
            String trimmed = q.trim();
            Specification<User> text = Specs.search(trimmed, "email", "firstname", "lastname", "phone");
            if (trimmed.matches("\\d+")) {
                Long id = Long.valueOf(trimmed);
                text = text.or((root, query, cb) -> cb.equal(root.get("id"), id));
            }
            spec = spec.and(text);
        }
        return userRepository.findAll(spec, pageable).map(this::toDto);
    }

    private static Specification<User> categorySpec(String category) {
        if (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category)) {
            return Specs.all();
        }
        if ("COMMUNITY".equalsIgnoreCase(category)) {
            return (root, query, cb) -> root.get("role").in(Role.COMMUNITY_ADMIN, Role.PLATFORM_ADMIN);
        }
        return Specs.eq("role", Role.valueOf(category.toUpperCase()));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Instant monthStart = LocalDate.now(Specs.ZONE).withDayOfMonth(1).atStartOfDay(Specs.ZONE).toInstant();
        Map<String, Object> stats = new LinkedHashMap<>();
        long all = 0;
        long allNew = 0;
        long communityCount = 0;
        long communityNew = 0;
        for (Role role : Role.values()) {
            long count = userRepository.countByRoleAndDeletedAtIsNull(role);
            long fresh = userRepository.countByRoleAndCreatedAtAfterAndDeletedAtIsNull(role, monthStart);
            all += count;
            allNew += fresh;
            if (role.isAdmin()) {
                communityCount += count;
                communityNew += fresh;
            } else {
                stats.put(role.name(), Summary.of("count", count, "newThisMonth", fresh));
            }
        }
        stats.put("COMMUNITY", Summary.of("count", communityCount, "newThisMonth", communityNew));
        stats.put("ALL", Summary.of("count", all, "newThisMonth", allNew));
        return stats;
    }

    public User getByIdOrThrow(Long id) {
        return userRepository.findById(id)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    @Transactional(readOnly = true)
    public UserSummaryDto get(Long id) {
        return toDto(getByIdOrThrow(id));
    }

    @Transactional
    public UserSummaryDto create(UpsertUserRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email already registered");
        }
        if (request.password() == null) {
            throw new ConflictException("PASSWORD_REQUIRED", "A temporary password is required for new users");
        }
        User user = new User();
        apply(user, request, email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user = userRepository.save(user);
        linkSchool(user, request.schoolId());
        return toDto(user);
    }

    @Transactional
    public UserSummaryDto update(Long id, UpsertUserRequest request, Long actingAdminId) {
        User user = getByIdOrThrow(id);
        String email = request.email().trim().toLowerCase();
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email already registered");
        }
        if (user.getId().equals(actingAdminId) && request.status() != null && request.status() != UserStatus.ACTIVE) {
            throw new ConflictException("CANNOT_CHANGE_SELF", "You cannot suspend or block your own account");
        }
        apply(user, request, email);
        user = userRepository.save(user);
        linkSchool(user, request.schoolId());
        return toDto(user);
    }

    private void apply(User user, UpsertUserRequest r, String email) {
        user.setFirstname(r.firstname().trim());
        user.setLastname(r.lastname().trim());
        user.setEmail(email);
        user.setPhone(r.phone());
        user.setCountry(r.country());
        user.setRole(r.role());
        if (r.status() != null) {
            user.setStatus(r.status());
        }
    }

    /** Makes the user the owner of the given school (admin re-assignment). */
    private void linkSchool(User user, Long schoolId) {
        if (schoolId == null || user.getRole() != Role.SCHOOL_ADMIN) {
            return;
        }
        SurfSchool school = surfSchoolService.getByIdOrThrow(schoolId);
        if (school.getOwner() != null && school.getOwner().getId().equals(user.getId())) {
            return;
        }
        surfSchoolRepository.findByOwnerId(user.getId()).ifPresent(existing -> {
            throw new ConflictException("OWNER_HAS_SCHOOL", "This user already manages " + existing.getName());
        });
        school.setOwner(user);
        surfSchoolRepository.save(school);
        surfSchoolService.logAction(school, SchoolAction.UPDATED, null, "School admin changed to " + user.getEmail());
    }

    @Transactional
    public UserSummaryDto changeStatus(Long id, UserStatus status, String reason, Long actingAdminId) {
        if (id.equals(actingAdminId) && status != UserStatus.ACTIVE) {
            throw new ConflictException("CANNOT_CHANGE_SELF", "You cannot suspend or block your own account");
        }
        User user = getByIdOrThrow(id);
        user.setStatus(status);
        user.setStatusReason(status == UserStatus.ACTIVE ? null : reason);
        return toDto(userRepository.save(user));
    }

    public UserSummaryDto suspend(Long id) {
        return changeStatus(id, UserStatus.SUSPENDED, null, null);
    }

    public UserSummaryDto reactivate(Long id) {
        return changeStatus(id, UserStatus.ACTIVE, null, null);
    }

    /** Soft delete: the account can no longer sign in and disappears from lists; its bookings stay for history. */
    @Transactional
    public void delete(Long id, Long actingAdminId) {
        if (id.equals(actingAdminId)) {
            throw new ConflictException("CANNOT_DELETE_SELF", "You cannot delete your own account");
        }
        User user = getByIdOrThrow(id);
        user.setDeletedAt(Instant.now());
        user.setStatus(UserStatus.BLOCKED);
        userRepository.save(user);
    }

    /** Generates and sets a temporary password, which is returned once so the admin can pass it on. */
    @Transactional
    public Map<String, Object> resetPassword(Long id) {
        User user = getByIdOrThrow(id);
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder("Av@");
        for (int i = 0; i < 9; i++) {
            sb.append(PASSWORD_CHARS.charAt(random.nextInt(PASSWORD_CHARS.length())));
        }
        user.setPassword(passwordEncoder.encode(sb.toString()));
        userRepository.save(user);
        return Summary.of("temporaryPassword", sb.toString());
    }

    private UserSummaryDto toDto(User user) {
        UserSummaryDto dto = UserMapper.toSummaryDto(user);
        if (user.getRole() == Role.SCHOOL_ADMIN && surfSchoolRepository != null) {
            surfSchoolRepository.findByOwnerId(user.getId()).ifPresent(s -> {
                dto.setSchoolId(s.getId());
                dto.setSchoolName(s.getName());
            });
        }
        return dto;
    }
}
