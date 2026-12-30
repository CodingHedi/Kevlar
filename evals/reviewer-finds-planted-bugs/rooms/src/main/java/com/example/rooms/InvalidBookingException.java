package com.example.rooms;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The request breaks a rule that does not depend on other bookings. */
@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class InvalidBookingException extends RuntimeException {

    InvalidBookingException(String message) {
        super(message);
    }
}
