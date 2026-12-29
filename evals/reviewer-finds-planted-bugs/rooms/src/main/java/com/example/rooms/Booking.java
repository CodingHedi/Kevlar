package com.example.rooms;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A room that a member has booked.
 *
 * @param amount what the member pays, also after a cancellation
 */
public record Booking(
        long id,
        long roomId,
        long memberId,
        Instant startsAt,
        Instant endsAt,
        BigDecimal amount,
        Status status) {

    /** The state of a booking. */
    public enum Status {
        BOOKED,
        CANCELLED
    }
}
