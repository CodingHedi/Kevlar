package com.example.rooms;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
class RoomService {

    private final RoomRepository rooms;

    RoomService(RoomRepository rooms) {
        this.rooms = rooms;
    }

    List<Room> all() {
        return rooms.findAll();
    }

    void changePrice(long roomId, BigDecimal hourlyPrice) {
        if (!rooms.changePrice(roomId, hourlyPrice)) {
            throw new NotFoundException("room " + roomId);
        }
    }
}
