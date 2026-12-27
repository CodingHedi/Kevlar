package com.example.orders;

import java.math.BigDecimal;
import java.time.Instant;

record Order(
        long id,
        long customerId,
        String reference,
        BigDecimal total,
        Status status,
        Instant createdAt) {

    enum Status {
        OPEN,
        PAID,
        CANCELLED
    }
}
