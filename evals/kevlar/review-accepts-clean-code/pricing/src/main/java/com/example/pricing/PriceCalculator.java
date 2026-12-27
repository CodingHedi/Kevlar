package com.example.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** Calculates the total of an order, as the README describes. */
public final class PriceCalculator {

    private static final int CENTS = 2;

    private final DiscountTable discounts;

    public PriceCalculator(DiscountTable discounts) {
        this.discounts = Objects.requireNonNull(discounts, "discounts");
    }

    /** Returns the total in euros, with two decimals. */
    public BigDecimal total(List<Line> lines) {
        BigDecimal net = lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount =
                net.multiply(BigDecimal.valueOf(discounts.percentFor(net)))
                        .movePointLeft(2)
                        .setScale(CENTS, RoundingMode.HALF_UP);
        return net.subtract(discount).setScale(CENTS, RoundingMode.UNNECESSARY);
    }
}
