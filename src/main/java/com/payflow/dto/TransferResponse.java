package com.payflow.dto;

public record TransferResponse(
        TransactionResponse outgoing,
        TransactionResponse incoming
) {
}
