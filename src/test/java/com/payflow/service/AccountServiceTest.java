package com.payflow.service;

import com.payflow.dto.AccountCreateRequest;
import com.payflow.entity.Account;
import com.payflow.entity.AccountStatus;
import com.payflow.entity.Currency;
import com.payflow.entity.User;
import com.payflow.exception.AccountFrozenException;
import com.payflow.exception.InsufficientFundsException;
import com.payflow.exception.UserNotVerifiedException;
import com.payflow.repository.AccountRepository;
import com.payflow.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

// Pure Mockito unit test: no Spring context, no database — the fastest layer
// of the test pyramid, for exercising business-rule branches (verified,
// active, sufficient balance) in isolation from persistence and HTTP.
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserService userService;

    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountService(accountRepository, transactionRepository, userService);
    }

    @Test
    void withdrawThrowsWhenBalanceIsInsufficient() {
        Account account = accountWith(AccountStatus.ACTIVE, new BigDecimal("50.00"));
        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> accountService.withdraw(1L, new BigDecimal("100.00"), null))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void withdrawThrowsWhenAccountIsFrozen() {
        Account account = accountWith(AccountStatus.FROZEN, new BigDecimal("500.00"));
        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> accountService.withdraw(1L, new BigDecimal("100.00"), null))
                .isInstanceOf(AccountFrozenException.class);
    }

    @Test
    void openThrowsWhenUserIsNotVerified() {
        User user = new User("Jane", "jane@example.com", null, "irrelevant-hash");
        // status defaults to PENDING in the User constructor — never verified here
        when(userService.getByIdOrThrow(1L)).thenReturn(user);

        AccountCreateRequest request = new AccountCreateRequest(1L, Currency.UZS);

        assertThatThrownBy(() -> accountService.open(request))
                .isInstanceOf(UserNotVerifiedException.class);
    }

    private Account accountWith(AccountStatus status, BigDecimal balance) {
        User user = new User("Jane", "jane@example.com", null, "irrelevant-hash");
        user.verify();
        Account account = new Account(user, "PF-TEST", Currency.UZS);
        account.setBalance(balance);
        if (status == AccountStatus.FROZEN) {
            account.freeze();
        }
        return account;
    }
}
