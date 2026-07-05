package com.payflow.dto;

import com.payflow.entity.TransactionStatus;
import com.payflow.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        Long id,
        TransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        TransactionStatus status,
        UUID reference,
        String counterpartyAccountNumber,
        Instant createdAt
) {
}
