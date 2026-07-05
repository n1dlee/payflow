package com.payflow.repository;

import com.payflow.entity.Account;
import com.payflow.entity.Currency;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import com.payflow.entity.TransactionType;
import com.payflow.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Мина №13: @DataJpaTest defaults to swapping in an embedded database, but this
// project has no H2 on the classpath — only the Postgres driver — so the swap
// would simply fail to find a candidate. Replace.NONE keeps the test on the
// real application-dev.yml datasource, so the SQL exercised here is the exact
// dialect that runs in prod. Each test method runs in its own transaction that
// rolls back afterward, so nothing written here lingers in payflow_dev.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountRepositoryTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findByAccountNumberReturnsTheMatchingAccount() {
        Account account = persistVerifiedAccount();

        Optional<Account> found = accountRepository.findByAccountNumber(account.getAccountNumber());

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(account.getId());
    }

    @Test
    void findByAccountNumberReturnsEmptyForUnknownNumber() {
        assertThat(accountRepository.findByAccountNumber("does-not-exist")).isEmpty();
    }

    // Proves the Мина №10 fix: the transactions collection must already be
    // populated by the JOIN FETCH driven by @EntityGraph, not require a
    // separate lazy-load per account when the caller reads it.
    @Test
    void findAllWithTransactionsEagerlyLoadsTheTransactionsCollection() {
        Account account = persistVerifiedAccount();
        Transaction transaction = new Transaction(account, TransactionType.DEPOSIT, new BigDecimal("50.00"),
                new BigDecimal("50.00"), TransactionStatus.COMPLETED, UUID.randomUUID(), null, null);
        transactionRepository.save(transaction);

        // Without this, `account` stays in the persistence context with the
        // plain empty ArrayList it was constructed with — the query below would
        // return that exact cached instance and never touch its transactions
        // field, passing for the wrong reason. Flush + clear forces a real
        // round trip, matching how a fresh request would actually see this data.
        entityManager.flush();
        entityManager.clear();

        List<Account> accounts = accountRepository.findAllWithTransactions();

        Account reloaded = accounts.stream()
                .filter(a -> a.getId().equals(account.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(reloaded.getTransactions()).hasSize(1);
    }

    private Account persistVerifiedAccount() {
        String email = "repo-test-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.save(new User("Repo Test", email, null, "irrelevant-hash"));
        user.verify();
        userRepository.save(user);
        return accountRepository.save(new Account(user, "TEST-" + UUID.randomUUID(), Currency.UZS));
    }
}
