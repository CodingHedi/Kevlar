package com.example.orders;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class OrderNotCancellableException extends RuntimeException {

    OrderNotCancellableException(long id, String reason) {
        super("order " + id + " cannot be cancelled: " + reason);
    }
}
