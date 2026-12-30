package com.example.rooms;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Another booking has the room at this time. The caller can offer another time. */
@ResponseStatus(HttpStatus.CONFLICT)
public class RoomTakenException extends Exception {

    RoomTakenException(long roomId, Instant startsAt) {
        super("room " + roomId + " is taken at " + startsAt);
    }
}
