package com.example.rooms;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

/** A room and the time for which a member wants it. */
public record Slot(@Positive long roomId, @NotNull Instant startsAt, @NotNull Instant endsAt) {}
