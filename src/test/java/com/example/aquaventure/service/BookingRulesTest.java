package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

import com.example.aquaventure.entity.BookingStatus;

class BookingRulesTest {

    private final Instant now = Instant.parse("2026-11-27T06:00:00Z");

    @Test
    void pendingOrAccepted_moreThan24hAway_canCancel() {
        Instant start = now.plus(25, ChronoUnit.HOURS);
        assertThat(BookingRules.canSurferCancel(BookingStatus.PENDING, start, now, 24)).isTrue();
        assertThat(BookingRules.canSurferCancel(BookingStatus.ACCEPTED, start, now, 24)).isTrue();
    }

    @Test
    void within24h_cannotCancel() {
        assertThat(BookingRules.canSurferCancel(BookingStatus.ACCEPTED, now.plus(23, ChronoUnit.HOURS), now, 24)).isFalse();
        assertThat(BookingRules.canSurferCancel(BookingStatus.PENDING, now.plus(24, ChronoUnit.HOURS), now, 24)).isFalse();
    }

    @Test
    void otherStatuses_cannotCancel() {
        Instant start = now.plus(5, ChronoUnit.DAYS);
        for (BookingStatus status : new BookingStatus[]{BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.REJECTED}) {
            assertThat(BookingRules.canSurferCancel(status, start, now, 24)).isFalse();
        }
    }

    @Test
    void cutoffIsConfigurable() {
        assertThat(BookingRules.canSurferCancel(BookingStatus.PENDING, now.plus(5, ChronoUnit.HOURS), now, 2)).isTrue();
    }

    @Test
    void bookingRefIsZeroPadded() {
        assertThat(BookingRules.formatRef(7)).isEqualTo("BK-0007");
        assertThat(BookingRules.formatRef(12345)).isEqualTo("BK-12345");
    }
}
