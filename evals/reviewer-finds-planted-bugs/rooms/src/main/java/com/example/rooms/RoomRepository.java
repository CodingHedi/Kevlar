package com.example.rooms;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RoomRepository {

    private final JdbcClient jdbc;

    RoomRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Room> findAll() {
        return jdbc.sql("SELECT id, name, hourly_price FROM room ORDER BY name").query(Room.class).list();
    }

    Optional<Room> find(long id) {
        return jdbc.sql("SELECT id, name, hourly_price FROM room WHERE id = :id")
                .param("id", id)
                .query(Room.class)
                .optional();
    }

    boolean changePrice(long id, BigDecimal hourlyPrice) {
        return jdbc.sql("UPDATE room SET hourly_price = :price WHERE id = :id")
                        .param("price", hourlyPrice)
                        .param("id", id)
                        .update()
                == 1;
    }
}
