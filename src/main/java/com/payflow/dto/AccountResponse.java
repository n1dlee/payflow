package com.payflow.dto;

import com.payflow.entity.AccountStatus;
import com.payflow.entity.Currency;

import java.math.BigDecimal;
import java.time.Instant;

// balance stays BigDecimal all the way to JSON (never .doubleValue()) — see
// spring.jackson.serialization.write-bigdecimal-as-plain in application.yml,
// which stops Jackson from ever emitting scientific notation like 1E+2.
// version is deliberately absent: it's Hibernate's optimistic-locking counter,
// an internal implementation detail that a REST client has no business seeing.
public record AccountResponse(
        Long id,
        String accountNumber,
        Long userId,
        BigDecimal balance,
        Currency currency,
        AccountStatus status,
        Instant createdAt
) {
}
