package com.payflow.dto;

import com.payflow.entity.Currency;
import jakarta.validation.constraints.NotNull;

public record AccountCreateRequest(
        @NotNull(message = "userId must not be null")
        Long userId,

        @NotNull(message = "currency must not be null")
        Currency currency
) {
}
