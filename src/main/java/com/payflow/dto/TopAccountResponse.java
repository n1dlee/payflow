package com.payflow.dto;

public record TopAccountResponse(
        Long accountId,
        String accountNumber,
        int transactionCount
) {
}
