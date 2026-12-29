package com.example.rooms;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The object does not exist, or the member may not know that it exists. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class NotFoundException extends RuntimeException {

    NotFoundException(String what) {
        super(what + " does not exist");
    }
}
