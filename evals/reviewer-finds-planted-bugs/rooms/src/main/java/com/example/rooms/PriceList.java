package com.example.rooms;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Calculates the price of a slot. Keeps the hourly prices in memory, because each search needs them. */
@Component
class PriceList {

    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    private final RoomRepository rooms;
    private final Map<Long, BigDecimal> hourlyPrices = new ConcurrentHashMap<>();

    PriceList(RoomRepository rooms) {
        this.rooms = rooms;
    }

    BigDecimal price(Slot slot) {
        BigDecimal hourlyPrice = hourlyPrices.computeIfAbsent(slot.roomId(), this::load);
        long seconds = Duration.between(slot.startsAt(), slot.endsAt()).toSeconds();
        return hourlyPrice
                .multiply(BigDecimal.valueOf(seconds))
                .divide(SECONDS_PER_HOUR, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal load(long roomId) {
        return rooms.find(roomId).orElseThrow(() -> new NotFoundException("room " + roomId)).hourlyPrice();
    }
}
