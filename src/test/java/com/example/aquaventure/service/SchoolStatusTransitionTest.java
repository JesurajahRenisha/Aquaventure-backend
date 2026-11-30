package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import com.example.aquaventure.entity.SchoolAction;
import com.example.aquaventure.entity.SchoolActivityLog;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.InvalidStateTransitionException;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.SchoolActivityLogRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;

/** Admin school status machine: PENDING → APPROVED/REJECTED, APPROVED ⇄ SUSPENDED, REJECTED → APPROVED, delete. */
class SchoolStatusTransitionTest {

    private final SurfSchoolRepository surfSchoolRepository = mock(SurfSchoolRepository.class);
    private final SchoolActivityLogRepository logRepository = mock(SchoolActivityLogRepository.class);
    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private SurfSchoolService service;
    private final User admin = new User();

    @BeforeEach
    void setUp() {
        service = new SurfSchoolService(surfSchoolRepository, mock(NotificationService.class));
        service.setActivityCollaborators(logRepository, bookingRepository);
        when(surfSchoolRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        admin.setId(99L);
    }

    private SurfSchool school(SchoolStatus status) {
        SurfSchool school = new SurfSchool();
        school.setId(1L);
        school.setName("Test School");
        User owner = new User();
        owner.setId(10L);
        school.setOwner(owner);
        school.setStatus(status);
        when(surfSchoolRepository.findById(1L)).thenReturn(Optional.of(school));
        return school;
    }

    private SchoolAction loggedAction() {
        ArgumentCaptor<SchoolActivityLog> captor = ArgumentCaptor.forClass(SchoolActivityLog.class);
        verify(logRepository).save(captor.capture());
        return captor.getValue().getAction();
    }

    @Test
    void approve_fromPending_logsApproved() {
        school(SchoolStatus.PENDING);
        assertThat(service.approve(1L, admin).getStatus()).isEqualTo(SchoolStatus.APPROVED);
        assertThat(loggedAction()).isEqualTo(SchoolAction.APPROVED);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"APPROVED", "REJECTED", "SUSPENDED"})
    void approve_fromNonPending_isRejected(SchoolStatus status) {
        school(status);
        assertThatThrownBy(() -> service.approve(1L, admin)).isInstanceOf(InvalidStateTransitionException.class);
        verify(logRepository, never()).save(any());
    }

    @Test
    void reject_fromPending_storesReasonAndLogs() {
        school(SchoolStatus.PENDING);
        SurfSchool result = service.reject(1L, "Missing licence", admin);
        assertThat(result.getStatus()).isEqualTo(SchoolStatus.REJECTED);
        assertThat(result.getRejectionReason()).isEqualTo("Missing licence");
        assertThat(loggedAction()).isEqualTo(SchoolAction.REJECTED);
    }

    @Test
    void reject_fromApproved_isRejected() {
        school(SchoolStatus.APPROVED);
        assertThatThrownBy(() -> service.reject(1L, "x", admin)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void suspend_fromApproved_storesReasonAndLogs() {
        school(SchoolStatus.APPROVED);
        SurfSchool result = service.suspend(1L, "Safety complaint", admin);
        assertThat(result.getStatus()).isEqualTo(SchoolStatus.SUSPENDED);
        assertThat(loggedAction()).isEqualTo(SchoolAction.SUSPENDED);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"PENDING", "REJECTED", "SUSPENDED"})
    void suspend_fromNonApproved_isRejected(SchoolStatus status) {
        school(status);
        assertThatThrownBy(() -> service.suspend(1L, null, admin)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"SUSPENDED", "REJECTED"})
    void reactivate_fromSuspendedOrRejected_becomesApproved(SchoolStatus status) {
        school(status);
        assertThat(service.reactivate(1L, admin).getStatus()).isEqualTo(SchoolStatus.APPROVED);
        assertThat(loggedAction()).isEqualTo(SchoolAction.REACTIVATED);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"PENDING", "APPROVED"})
    void reactivate_fromPendingOrApproved_isRejected(SchoolStatus status) {
        school(status);
        assertThatThrownBy(() -> service.reactivate(1L, admin)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"APPROVED", "SUSPENDED"})
    void delete_fromApprovedOrSuspended_softDeletes(SchoolStatus status) {
        SurfSchool school = school(status);
        service.delete(1L, admin);
        assertThat(school.getDeletedAt()).isNotNull();
        assertThat(school.getStatus()).isEqualTo(SchoolStatus.SUSPENDED);
        assertThat(loggedAction()).isEqualTo(SchoolAction.DELETED);
    }

    @ParameterizedTest
    @EnumSource(value = SchoolStatus.class, names = {"PENDING", "REJECTED"})
    void delete_fromPendingOrRejected_isRejected(SchoolStatus status) {
        school(status);
        assertThatThrownBy(() -> service.delete(1L, admin)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void delete_withFutureAcceptedBookings_isBlocked() {
        school(SchoolStatus.APPROVED);
        when(bookingRepository.existsFutureAcceptedForSchool(anyLong(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.delete(1L, admin)).isInstanceOf(ConflictException.class);
    }

    @Test
    void allowedActions_matchTheAdminMenu() {
        assertThat(SurfSchoolService.allowedActions(SchoolStatus.PENDING)).containsExactly("approve", "reject", "view", "activity");
        assertThat(SurfSchoolService.allowedActions(SchoolStatus.APPROVED)).containsExactly("suspend", "view", "activity", "delete");
        assertThat(SurfSchoolService.allowedActions(SchoolStatus.SUSPENDED)).containsExactly("reactivate", "view", "activity", "delete");
    }
}
