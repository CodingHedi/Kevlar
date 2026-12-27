package com.example.pricing;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** The discount levels of a shop. */
public record DiscountTable(List<Level> levels) {

    /** From this net amount on, the discount is {@code percent}. */
    public record Level(BigDecimal minimum, int percent) {

        public Level {
            Objects.requireNonNull(minimum, "minimum");
            if (minimum.signum() < 0) {
                throw new IllegalArgumentException("the minimum is negative: " + minimum);
            }
            if (percent < 0 || percent > 100) {
                throw new IllegalArgumentException("not a percentage: " + percent);
            }
        }
    }

    public DiscountTable {
        levels = List.copyOf(levels);
        // Without the zeros, because 100 and 100.00 are the same minimum.
        long minimums = levels.stream().map(level -> level.minimum().stripTrailingZeros()).distinct().count();
        if (minimums != levels.size()) {
            throw new IllegalArgumentException("two levels have the same minimum: " + levels);
        }
    }

    int percentFor(BigDecimal net) {
        return levels.stream()
                .filter(level -> level.minimum().compareTo(net) <= 0)
                .max(Comparator.comparing(Level::minimum))
                .map(Level::percent)
                .orElse(0);
    }
}
