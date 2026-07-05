package com.payflow.mapper;

import com.payflow.dto.TransactionResponse;
import com.payflow.entity.Transaction;

public final class TransactionMapper {

    private TransactionMapper() {
    }

    public static TransactionResponse toResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getStatus(),
                transaction.getReference(),
                transaction.getCounterpartyAccountNumber(),
                transaction.getCreatedAt()
        );
    }
}
