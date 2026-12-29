package com.example.rooms;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bookings")
class BookingController {

    private static final Logger log = LoggerFactory.getLogger(BookingController.class);

    private final BookingService service;
    private final Mailer mailer;

    BookingController(BookingService service, Mailer mailer) {
        this.service = service;
        this.mailer = mailer;
    }

    @GetMapping
    List<Booking> list(
            @AuthenticationPrincipal Member actor,
            @RequestParam(defaultValue = "start") String sort,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
            @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return service.list(actor, sort, direction, limit, offset);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Booking book(@AuthenticationPrincipal Member actor, @RequestBody @Valid Slot slot) throws RoomTakenException {
        Booking booking = service.book(actor, slot);
        confirm(actor, "Your booking " + booking.id() + " is confirmed.");
        return booking;
    }

    @PostMapping("/series")
    @ResponseStatus(HttpStatus.CREATED)
    List<Booking> bookSeries(
            @AuthenticationPrincipal Member actor,
            @RequestParam @Min(2) @Max(26) int weeks,
            @RequestBody @Valid Slot first)
            throws RoomTakenException {
        List<Booking> series = service.bookSeries(actor, first, weeks);
        confirm(actor, "Your " + series.size() + " bookings are confirmed.");
        return series;
    }

    @PutMapping("/{id}/slot")
    Booking move(@AuthenticationPrincipal Member actor, @PathVariable long id, @RequestBody @Valid Slot to)
            throws RoomTakenException {
        return service.move(actor, id, to);
    }

    @PostMapping("/{id}/cancellation")
    Cancellation cancel(@AuthenticationPrincipal Member actor, @PathVariable long id) {
        return new Cancellation(service.cancel(actor, id));
    }

    private void confirm(Member member, String text) {
        try {
            mailer.send(member.email(), "Your booking", text);
        } catch (MailFailedException e) {
            log.warn("Could not send a confirmation to member {}", member.id(), e);
        }
    }

    record Cancellation(BigDecimal amount) {}
}
