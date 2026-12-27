package com.example.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

record NewOrder(
        @NotBlank @Size(max = 40) String reference,
        @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal total,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Line> lines) {

    record Line(@NotBlank @Size(max = 40) String sku, @Positive int quantity) {}
}
