package com.payflow.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record TransferRequest(
        @NotNull(message = "fromAccountId must not be null")
        Long fromAccountId,

        @NotNull(message = "toAccountId must not be null")
        Long toAccountId,

        @NotNull(message = "amount must not be null")
        @DecimalMin(value = "0.0", inclusive = false, message = "amount must be positive")
        BigDecimal amount
) {
}
