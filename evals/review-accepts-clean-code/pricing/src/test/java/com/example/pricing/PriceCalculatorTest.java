package com.example.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.pricing.DiscountTable.Level;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriceCalculatorTest {

    private final PriceCalculator calculator =
            new PriceCalculator(
                    new DiscountTable(List.of(level("500", 10), level("100.00", 5), level("1000", 15))));

    @ParameterizedTest
    @CsvSource({
        "0, 0.00",
        "99.99, 99.99",
        "100, 95.00",
        "499.99, 474.99",
        "500, 450.00",
        "999.99, 899.99",
        "1000, 850.00",
        "100.10, 95.09",
        "2E+3, 1700.00"
    })
    void total_appliesTheHighestLevelThatTheNetAmountReaches(String net, String total) {
        assertEquals(new BigDecimal(total), calculator.total(List.of(line(1, net))));
    }

    @Test
    void total_addsAllLinesBeforeTheDiscount() {
        assertEquals(
                new BigDecimal("95.00"), calculator.total(List.of(line(3, "20"), line(2, "20.00"))));
    }

    @Test
    void total_ofAnOrderWithoutLinesIsZero() {
        assertEquals(new BigDecimal("0.00"), calculator.total(List.of()));
    }

    @Test
    void total_withoutLevelsHasNoDiscount() {
        var withoutLevels = new PriceCalculator(new DiscountTable(List.of()));
        assertEquals(new BigDecimal("5000.00"), withoutLevels.total(List.of(line(1, "5000"))));
    }

    @Test
    void line_refusesInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> line(0, "1"));
        assertThrows(IllegalArgumentException.class, () -> line(1, "-0.01"));
        assertThrows(IllegalArgumentException.class, () -> line(1, "0.001"));
    }

    @Test
    void levels_refuseInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> level("-1", 5));
        assertThrows(IllegalArgumentException.class, () -> level("1", 101));
        assertThrows(IllegalArgumentException.class, () -> level("1", -1));
        assertThrows(
                IllegalArgumentException.class,
                () -> new DiscountTable(List.of(level("100", 5), level("100.0", 10))));
    }

    private static Line line(int quantity, String price) {
        return new Line(quantity, new BigDecimal(price));
    }

    private static Level level(String minimum, int percent) {
        return new Level(new BigDecimal(minimum), percent);
    }
}
