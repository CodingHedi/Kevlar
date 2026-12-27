package com.example.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/** One line of an order. The unit price is in euros, with at most two decimals. */
public record Line(int quantity, BigDecimal unitPrice) {

    public Line {
        Objects.requireNonNull(unitPrice, "unitPrice");
        if (quantity < 1) {
            throw new IllegalArgumentException("the quantity must be positive, got " + quantity);
        }
        if (unitPrice.signum() < 0) {
            throw new IllegalArgumentException("the unit price is negative: " + unitPrice);
        }
        if (unitPrice.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("the unit price has parts of a cent: " + unitPrice);
        }
    }

    BigDecimal amount() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
