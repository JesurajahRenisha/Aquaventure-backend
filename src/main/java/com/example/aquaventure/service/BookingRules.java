package com.example.aquaventure.service;

import java.time.Duration;
import java.time.Instant;

import com.example.aquaventure.entity.BookingStatus;

/** Pure booking rules (no Spring), so they can be unit-tested and reused for the canCancel flag. */
public final class BookingRules {

    private BookingRules() {
    }

    /** A surfer can cancel only PENDING/ACCEPTED bookings whose slot starts more than {@code cutoffHours} from now. */
    public static boolean canSurferCancel(BookingStatus status, Instant slotStart, Instant now, long cutoffHours) {
        if (status != BookingStatus.PENDING && status != BookingStatus.ACCEPTED) {
            return false;
        }
        return slotStart.isAfter(now.plus(Duration.ofHours(cutoffHours)));
    }

    public static String formatRef(long id) {
        return String.format("BK-%04d", id);
    }
}
