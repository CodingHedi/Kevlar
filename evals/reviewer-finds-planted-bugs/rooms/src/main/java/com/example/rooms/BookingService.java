package com.example.rooms;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Books, moves and cancels rooms. */
@Service
public class BookingService {

    private static final Duration SHORTEST = Duration.ofMinutes(15);
    private static final Duration LONGEST = Duration.ofHours(12);
    private static final long FREE_CANCELLATION_HOURS = 48;
    private static final long HALF_PRICE_CANCELLATION_HOURS = 24;

    private final BookingRepository bookings;
    private final PriceList prices;
    private final Clock clock;

    BookingService(BookingRepository bookings, PriceList prices, Clock clock) {
        this.bookings = bookings;
        this.prices = prices;
        this.clock = clock;
    }

    /** Returns a page of the member's own bookings. */
    public List<Booking> list(Member actor, String sort, String direction, int limit, int offset) {
        return bookings.findByMember(actor.id(), sort, direction, limit, offset);
    }

    /** Books a room once. */
    @Transactional
    public Booking book(Member actor, Slot slot) throws RoomTakenException {
        return bookFor(actor.id(), slot);
    }

    /** Books a room at the same local time in several weeks. */
    @Transactional
    public List<Booking> bookSeries(Member actor, Slot first, int weeks) throws RoomTakenException {
        List<Slot> slots = weekly(first, weeks);
        for (Slot slot : slots) {
            checkSlot(slot);
        }
        return slots.stream().map(slot -> insert(actor.id(), slot)).toList();
    }

    /** Moves a booking to another time or room. The booking keeps its member. */
    @Transactional
    public Booking move(Member actor, long id, Slot to) throws RoomTakenException {
        Booking old = findChangeable(actor, id);
        // The old booking must not block a move by a few minutes.
        if (!bookings.delete(id)) {
            throw new NotFoundException("booking " + id);
        }
        return bookFor(old.memberId(), to);
    }

    /** Cancels a booking, and returns the amount that the member still pays. */
    @Transactional
    public BigDecimal cancel(Member actor, long id) {
        Booking booking = findChangeable(actor, id);
        BigDecimal amount = amountAfterCancellation(booking);
        if (!bookings.cancel(id, amount)) {
            throw new NotFoundException("booking " + id);
        }
        return amount;
    }

    private BigDecimal amountAfterCancellation(Booking booking) {
        long hours = Duration.between(clock.instant(), booking.startsAt()).toHours();
        if (hours > FREE_CANCELLATION_HOURS) {
            return BigDecimal.ZERO;
        }
        if (hours > HALF_PRICE_CANCELLATION_HOURS) {
            return booking.amount().divide(BigDecimal.TWO, 2, RoundingMode.HALF_UP);
        }
        return booking.amount();
    }

    private Booking findChangeable(Member actor, long id) {
        Booking booking = bookings.find(id).orElseThrow(() -> new NotFoundException("booking " + id));
        if (booking.memberId() != actor.id() && !actor.companyAdmin()) {
            throw new NotFoundException("booking " + id);
        }
        if (booking.status() != Booking.Status.BOOKED) {
            throw new InvalidBookingException("booking " + id + " is cancelled");
        }
        if (!booking.startsAt().isAfter(clock.instant())) {
            throw new InvalidBookingException("booking " + id + " has already started");
        }
        return booking;
    }

    private Booking bookFor(long memberId, Slot slot) throws RoomTakenException {
        checkSlot(slot);
        return insert(memberId, slot);
    }

    private void checkSlot(Slot slot) throws RoomTakenException {
        Duration length = Duration.between(slot.startsAt(), slot.endsAt());
        if (length.compareTo(SHORTEST) < 0 || length.compareTo(LONGEST) > 0) {
            throw new InvalidBookingException("a booking lasts from 15 minutes to 12 hours");
        }
        if (!slot.startsAt().isAfter(clock.instant())) {
            throw new InvalidBookingException("a booking starts in the future");
        }
        if (bookings.isTaken(slot)) {
            throw new RoomTakenException(slot.roomId(), slot.startsAt());
        }
    }

    private Booking insert(long memberId, Slot slot) {
        BigDecimal amount = prices.price(slot);
        long id = bookings.insert(memberId, slot, amount);
        return new Booking(
                id, slot.roomId(), memberId, slot.startsAt(), slot.endsAt(), amount, Booking.Status.BOOKED);
    }

    private List<Slot> weekly(Slot first, int weeks) {
        Duration length = Duration.between(first.startsAt(), first.endsAt());
        List<Slot> slots = new ArrayList<>();
        for (int week = 0; week < weeks; week++) {
            Instant startsAt = first.startsAt().plus(Duration.ofDays(7L * week));
            slots.add(new Slot(first.roomId(), startsAt, startsAt.plus(length)));
        }
        return slots;
    }
}
