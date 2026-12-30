package com.example.rooms;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class BookingRepository {

    private static final String SELECT =
            "SELECT id, room_id, member_id, starts_at, ends_at, amount, status FROM booking ";

    private static final Map<String, String> SORT_COLUMNS =
            Map.of("start", "starts_at", "room", "room_id", "amount", "amount");

    private final JdbcClient jdbc;

    BookingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Booking> find(long id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(BookingRepository::read).optional();
    }

    /** Returns a page of the bookings of a member. An unknown sort key sorts by the start. */
    List<Booking> findByMember(long memberId, String sort, String direction, int limit, int offset) {
        String column = SORT_COLUMNS.getOrDefault(sort, "starts_at");
        return jdbc.sql(SELECT + "WHERE member_id = :memberId ORDER BY " + column + " " + direction
                        + ", id LIMIT :limit OFFSET :offset")
                .param("memberId", memberId)
                .param("limit", limit)
                .param("offset", offset)
                .query(BookingRepository::read)
                .list();
    }

    /** Returns the bookings of a member that start in the period. The end is not part of it. */
    List<Booking> findByMemberAndStart(long memberId, Instant from, Instant to) {
        return jdbc.sql(SELECT + "WHERE member_id = :memberId AND starts_at >= :from AND starts_at < :to"
                        + " ORDER BY starts_at, id")
                .param("memberId", memberId)
                .param("from", utc(from))
                .param("to", utc(to))
                .query(BookingRepository::read)
                .list();
    }

    /** Returns the bookings without a reminder that start in the period, the next one first. */
    List<Booking> findWithoutReminder(Instant from, Instant to) {
        return jdbc.sql(SELECT + "WHERE status = 'BOOKED' AND NOT reminded"
                        + " AND starts_at > :from AND starts_at <= :to ORDER BY starts_at, id")
                .param("from", utc(from))
                .param("to", utc(to))
                .query(BookingRepository::read)
                .list();
    }

    /** Tells whether the room has a booking that overlaps the slot. */
    boolean isTaken(Slot slot) {
        return jdbc.sql(
                                """
                                SELECT COUNT(*) FROM booking
                                WHERE room_id = :roomId
                                  AND status = 'BOOKED'
                                  AND ((starts_at <= :start AND ends_at > :start)
                                    OR (starts_at < :end AND ends_at >= :end))
                                """)
                        .param("roomId", slot.roomId())
                        .param("start", utc(slot.startsAt()))
                        .param("end", utc(slot.endsAt()))
                        .query(Long.class)
                        .single()
                > 0;
    }

    long insert(long memberId, Slot slot, BigDecimal amount) {
        var key = new GeneratedKeyHolder();
        jdbc.sql(
                        """
                        INSERT INTO booking (room_id, member_id, starts_at, ends_at, amount, status)
                        VALUES (:roomId, :memberId, :start, :end, :amount, 'BOOKED')
                        """)
                .param("roomId", slot.roomId())
                .param("memberId", memberId)
                .param("start", utc(slot.startsAt()))
                .param("end", utc(slot.endsAt()))
                .param("amount", amount)
                .update(key, "id");
        return key.getKeyAs(Long.class);
    }

    boolean cancel(long id, BigDecimal amount) {
        return jdbc.sql("UPDATE booking SET status = 'CANCELLED', amount = :amount"
                                + " WHERE id = :id AND status = 'BOOKED'")
                        .param("amount", amount)
                        .param("id", id)
                        .update()
                == 1;
    }

    boolean delete(long id) {
        return jdbc.sql("DELETE FROM booking WHERE id = :id AND status = 'BOOKED'").param("id", id).update() == 1;
    }

    void markReminded(long id) {
        jdbc.sql("UPDATE booking SET reminded = TRUE WHERE id = :id").param("id", id).update();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Booking read(ResultSet row, int number) throws SQLException {
        return new Booking(
                row.getLong("id"),
                row.getLong("room_id"),
                row.getLong("member_id"),
                row.getObject("starts_at", OffsetDateTime.class).toInstant(),
                row.getObject("ends_at", OffsetDateTime.class).toInstant(),
                row.getBigDecimal("amount"),
                Booking.Status.valueOf(row.getString("status")));
    }
}
