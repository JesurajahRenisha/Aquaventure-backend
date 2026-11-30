package com.example.aquaventure.controller.school;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.common.PageResponse;
import com.example.aquaventure.dto.school.EquipmentDto;
import com.example.aquaventure.dto.school.InstructorDto;
import com.example.aquaventure.dto.school.LessonDto;
import com.example.aquaventure.dto.school.LessonSlotDto;
import com.example.aquaventure.dto.school.SchoolProfileDto;
import com.example.aquaventure.dto.school.UpdateSchoolProfileRequest;
import com.example.aquaventure.dto.school.UpsertEquipmentRequest;
import com.example.aquaventure.dto.school.UpsertInstructorRequest;
import com.example.aquaventure.dto.school.UpsertLessonRequest;
import com.example.aquaventure.dto.school.UpsertLessonSlotRequest;
import com.example.aquaventure.entity.EquipmentStatus;
import com.example.aquaventure.entity.EquipmentType;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.EquipmentService;
import com.example.aquaventure.service.InstructorService;
import com.example.aquaventure.service.LessonService;
import com.example.aquaventure.service.LessonSlotService;
import com.example.aquaventure.service.SchoolProfileService;

import jakarta.validation.Valid;

/**
 * Surf Provider (SCHOOL_ADMIN) management endpoints. Everything is scoped to the caller's own school.
 * Read endpoints work in any school status; creating/changing lessons, slots, instructors and equipment
 * requires an APPROVED school.
 */
@RestController
@RequestMapping("/api/school/me")
@PreAuthorize("hasRole('SCHOOL_ADMIN')")
public class SchoolAdminController {

    private final SchoolProfileService schoolProfileService;
    private final InstructorService instructorService;
    private final LessonService lessonService;
    private final LessonSlotService lessonSlotService;
    private final EquipmentService equipmentService;

    public SchoolAdminController(SchoolProfileService schoolProfileService, InstructorService instructorService,
                                  LessonService lessonService, LessonSlotService lessonSlotService,
                                  EquipmentService equipmentService) {
        this.schoolProfileService = schoolProfileService;
        this.instructorService = instructorService;
        this.lessonService = lessonService;
        this.lessonSlotService = lessonSlotService;
        this.equipmentService = equipmentService;
    }

    // --- profile (allowed in any status) ---

    @GetMapping
    public ApiResponse<SchoolProfileDto> getProfile(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(schoolProfileService.getOwnProfile(principal.getId()));
    }

    @PutMapping
    public ApiResponse<SchoolProfileDto> updateProfile(@AuthenticationPrincipal UserPrincipal principal,
                                                         @Valid @RequestBody UpdateSchoolProfileRequest request) {
        return ApiResponse.ok(schoolProfileService.updateOwnProfile(principal.getId(), request));
    }

    @GetMapping("/profile")
    public ApiResponse<SchoolProfileDto> getProfileAlias(@AuthenticationPrincipal UserPrincipal principal) {
        return getProfile(principal);
    }

    @PutMapping("/profile")
    public ApiResponse<SchoolProfileDto> updateProfileAlias(@AuthenticationPrincipal UserPrincipal principal,
                                                              @Valid @RequestBody UpdateSchoolProfileRequest request) {
        return updateProfile(principal, request);
    }

    // --- instructors ---

    @GetMapping("/instructors")
    public ApiResponse<PageResponse<InstructorDto>> listInstructors(@AuthenticationPrincipal UserPrincipal principal,
                                                                      @RequestParam(required = false) InstructorStatus status,
                                                                      @RequestParam(required = false) SkillLevel skillLevel,
                                                                      @RequestParam(required = false) String q,
                                                                      Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(instructorService.list(principal.getId(), status, skillLevel, q, pageable)));
    }

    @GetMapping("/instructors/summary")
    public ApiResponse<Map<String, Object>> instructorSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(instructorService.summary(principal.getId()));
    }

    @GetMapping("/instructors/{id}")
    public ApiResponse<InstructorDto> getInstructor(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(instructorService.get(principal.getId(), id));
    }

    @PostMapping("/instructors")
    public ResponseEntity<ApiResponse<InstructorDto>> createInstructor(@AuthenticationPrincipal UserPrincipal principal,
                                                                        @Valid @RequestBody UpsertInstructorRequest request) {
        InstructorDto dto = instructorService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @PutMapping("/instructors/{id}")
    public ApiResponse<InstructorDto> updateInstructor(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id,
                                                         @Valid @RequestBody UpsertInstructorRequest request) {
        return ApiResponse.ok(instructorService.update(principal.getId(), id, request));
    }

    @DeleteMapping("/instructors/{id}")
    public ApiResponse<Map<String, Object>> deleteInstructor(@AuthenticationPrincipal UserPrincipal principal,
                                                              @PathVariable Long id) {
        return ApiResponse.ok(instructorService.delete(principal.getId(), id));
    }

    // --- lessons ---

    @GetMapping("/lessons")
    public ApiResponse<PageResponse<LessonDto>> listLessons(@AuthenticationPrincipal UserPrincipal principal,
                                                              @RequestParam(required = false) LessonType type,
                                                              @RequestParam(required = false) SkillLevel skillLevel,
                                                              @RequestParam(required = false) String status,
                                                              @RequestParam(required = false) String q,
                                                              Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(lessonService.list(principal.getId(), type, skillLevel, status, q, pageable)));
    }

    @GetMapping("/lessons/summary")
    public ApiResponse<Map<String, Object>> lessonSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(lessonService.summary(principal.getId()));
    }

    @GetMapping("/lessons/{id}")
    public ApiResponse<LessonDto> getLesson(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(lessonService.get(principal.getId(), id));
    }

    @PostMapping("/lessons")
    public ResponseEntity<ApiResponse<LessonDto>> createLesson(@AuthenticationPrincipal UserPrincipal principal,
                                                                 @Valid @RequestBody UpsertLessonRequest request) {
        LessonDto dto = lessonService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @PutMapping("/lessons/{id}")
    public ApiResponse<LessonDto> updateLesson(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable Long id,
                                                 @Valid @RequestBody UpsertLessonRequest request) {
        return ApiResponse.ok(lessonService.update(principal.getId(), id, request));
    }

    @DeleteMapping("/lessons/{id}")
    public ApiResponse<Map<String, Object>> deleteLesson(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable Long id) {
        return ApiResponse.ok(lessonService.delete(principal.getId(), id));
    }

    // --- slots ---

    @GetMapping("/slots")
    public ApiResponse<PageResponse<LessonSlotDto>> listSlots(@AuthenticationPrincipal UserPrincipal principal,
                                                                @RequestParam(required = false) Long lessonId,
                                                                @RequestParam(required = false) Long instructorId,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                                @RequestParam(required = false) String availability,
                                                                @RequestParam(required = false) String q,
                                                                Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(lessonSlotService.list(principal.getId(), lessonId, instructorId, from, to,
                availability, q, pageable)));
    }

    @GetMapping("/slots/summary")
    public ApiResponse<Map<String, Object>> slotSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(lessonSlotService.summary(principal.getId()));
    }

    @GetMapping("/slots/{id}")
    public ApiResponse<LessonSlotDto> getSlot(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(lessonSlotService.get(principal.getId(), id));
    }

    @PostMapping("/slots")
    public ResponseEntity<ApiResponse<LessonSlotDto>> createSlot(@AuthenticationPrincipal UserPrincipal principal,
                                                                   @Valid @RequestBody UpsertLessonSlotRequest request) {
        LessonSlotDto dto = lessonSlotService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @PutMapping("/slots/{id}")
    public ApiResponse<LessonSlotDto> updateSlot(@AuthenticationPrincipal UserPrincipal principal,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody UpsertLessonSlotRequest request) {
        return ApiResponse.ok(lessonSlotService.update(principal.getId(), id, request));
    }

    @DeleteMapping("/slots/{id}")
    public ApiResponse<Void> deleteSlot(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        lessonSlotService.delete(principal.getId(), id);
        return ApiResponse.ok(null);
    }

    // --- equipment ---

    @GetMapping("/equipment")
    public ApiResponse<PageResponse<EquipmentDto>> listEquipment(@AuthenticationPrincipal UserPrincipal principal,
                                                                   @RequestParam(required = false) EquipmentType type,
                                                                   @RequestParam(required = false) EquipmentStatus status,
                                                                   @RequestParam(required = false) String q,
                                                                   Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(equipmentService.list(principal.getId(), type, status, q, pageable)));
    }

    @GetMapping("/equipment/summary")
    public ApiResponse<Map<String, Object>> equipmentSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(equipmentService.summary(principal.getId()));
    }

    @GetMapping("/equipment/{id}")
    public ApiResponse<EquipmentDto> getEquipment(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(equipmentService.get(principal.getId(), id));
    }

    @PostMapping("/equipment")
    public ResponseEntity<ApiResponse<EquipmentDto>> createEquipment(@AuthenticationPrincipal UserPrincipal principal,
                                                                       @Valid @RequestBody UpsertEquipmentRequest request) {
        EquipmentDto dto = equipmentService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @PutMapping("/equipment/{id}")
    public ApiResponse<EquipmentDto> updateEquipment(@AuthenticationPrincipal UserPrincipal principal,
                                                       @PathVariable Long id,
                                                       @Valid @RequestBody UpsertEquipmentRequest request) {
        return ApiResponse.ok(equipmentService.update(principal.getId(), id, request));
    }

    @DeleteMapping("/equipment/{id}")
    public ApiResponse<Void> deleteEquipment(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        equipmentService.delete(principal.getId(), id);
        return ApiResponse.ok(null);
    }
}
