package com.payflow.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// Shared by deposit and withdraw — both take just an amount. The DecimalMin
// check is the *format* half of Мина №6 (amount > 0); "sufficient balance" is a
// business rule and is checked in the service layer instead, where it belongs.
public record AmountRequest(
        @NotNull(message = "amount must not be null")
        @DecimalMin(value = "0.0", inclusive = false, message = "amount must be positive")
        BigDecimal amount
) {
}
