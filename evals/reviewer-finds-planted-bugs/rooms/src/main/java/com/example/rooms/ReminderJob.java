package com.example.rooms;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reminds members of the bookings of the next 24 hours. */
@Component
class ReminderJob {

    private static final Duration NOTICE = Duration.ofHours(24);

    private final BookingRepository bookings;
    private final MemberRepository members;
    private final Mailer mailer;
    private final Clock clock;

    ReminderJob(BookingRepository bookings, MemberRepository members, Mailer mailer, Clock clock) {
        this.bookings = bookings;
        this.members = members;
        this.mailer = mailer;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT5M")
    void sendReminders() {
        Instant now = clock.instant();
        for (Booking booking : bookings.findWithoutReminder(now, now.plus(NOTICE))) {
            remind(booking);
        }
    }

    private void remind(Booking booking) {
        Member member = members.get(booking.memberId());
        mailer.send(member.email(), "Your booking", "Your booking " + booking.id() + " starts soon.");
        bookings.markReminded(booking.id());
    }
}
