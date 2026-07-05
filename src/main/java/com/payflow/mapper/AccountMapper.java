package com.payflow.mapper;

import com.payflow.dto.AccountResponse;
import com.payflow.entity.Account;

public final class AccountMapper {

    private AccountMapper() {
    }

    public static AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                // Reading the id off a lazy proxy never triggers a DB hit — Hibernate
                // already knows the FK value without loading the full User row.
                account.getUser().getId(),
                account.getBalance(),
                account.getCurrency(),
                account.getStatus(),
                account.getCreatedAt()
        );
    }
}
