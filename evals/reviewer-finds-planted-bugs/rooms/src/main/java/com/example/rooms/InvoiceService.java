package com.example.rooms;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;

/** Collects what a member pays for a month. */
@Service
public class InvoiceService {

    private final BookingRepository bookings;

    InvoiceService(BookingRepository bookings) {
        this.bookings = bookings;
    }

    /** Returns the invoice of the member for all bookings that start in the month. */
    public Invoice invoice(Member member, YearMonth month) {
        Instant from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<Booking> lines = bookings.findByMemberAndStart(member.id(), from, to);
        BigDecimal total = lines.stream().map(Booking::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Invoice(month, lines, total);
    }

    /** The bookings of a month and their sum. */
    public record Invoice(YearMonth month, List<Booking> bookings, BigDecimal total) {}
}
