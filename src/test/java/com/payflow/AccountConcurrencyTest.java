package com.payflow;

import com.payflow.entity.Account;
import com.payflow.entity.Currency;
import com.payflow.entity.User;
import com.payflow.repository.AccountRepository;
import com.payflow.repository.UserRepository;
import com.payflow.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Runs against the real local PostgreSQL (payflow_dev), the same database used
// for dev — see application-dev.yml. There's no Testcontainers here because
// Docker isn't available in this environment; the project's own guidance
// ("PostgreSQL in dev and in tests, never H2") is satisfied by pointing tests
// at the same real Postgres instance instead of a throwaway container.
@SpringBootTest
class AccountConcurrencyTest {

    private static final int THREADS = 5;
    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("1000.00");
    private static final BigDecimal AMOUNT_EACH = new BigDecimal("200.00");

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    // Мина №11, optimistic side: @Version guarantees the balance is never
    // corrupted, but it does not guarantee every request succeeds — a losing
    // transaction gets ObjectOptimisticLockingFailureException instead of
    // silently overwriting someone else's update. The invariant this test
    // checks is consistency (balance matches exactly the successful attempts),
    // not that a fixed number of attempts succeed — that count depends on
    // thread scheduling and isn't deterministic.
    @Test
    void optimisticLockingNeverCorruptsBalanceUnderConcurrentWithdrawals() throws Exception {
        Account account = openVerifiedAccountWithBalance();
        AtomicInteger successes = new AtomicInteger();

        runConcurrently(THREADS, () -> {
            try {
                accountService.withdraw(account.getId(), AMOUNT_EACH, null);
                successes.incrementAndGet();
            } catch (ObjectOptimisticLockingFailureException expectedUnderContention) {
                // this attempt lost the race; balance must reflect only the winners
            }
        });

        Account reloaded = accountRepository.findById(account.getId()).orElseThrow();
        BigDecimal expected = INITIAL_BALANCE.subtract(AMOUNT_EACH.multiply(BigDecimal.valueOf(successes.get())));
        assertEquals(0, reloaded.getBalance().compareTo(expected),
                "balance must exactly reflect the number of withdrawals that actually succeeded");
        assertTrue(reloaded.getBalance().compareTo(BigDecimal.ZERO) >= 0, "balance must never go negative");
    }

    // Мина №11, pessimistic side: SELECT ... FOR UPDATE serializes access to the
    // row, so every concurrent withdrawal eventually runs — none are rejected —
    // at the cost of waiting in line instead of running in parallel.
    @Test
    void pessimisticLockingSerializesConcurrentWithdrawalsWithoutFailures() throws Exception {
        Account account = openVerifiedAccountWithBalance();

        runConcurrently(THREADS, () -> accountService.withdrawPessimistic(account.getId(), AMOUNT_EACH));

        Account reloaded = accountRepository.findById(account.getId()).orElseThrow();
        assertEquals(0, reloaded.getBalance().compareTo(BigDecimal.ZERO),
                "all 5 withdrawals of 200 from a balance of 1000 must succeed when serialized");
    }

    private void runConcurrently(int threadCount, Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                tasks.add(() -> {
                    task.run();
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdown();
        }
    }

    private Account openVerifiedAccountWithBalance() {
        String email = "concurrency-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.save(new User("Concurrency Test", email, null, "irrelevant-hash"));
        user.verify();
        userRepository.save(user);
        Account account = accountRepository.save(new Account(user, "TEST-" + UUID.randomUUID(), Currency.UZS));
        accountService.deposit(account.getId(), INITIAL_BALANCE);
        return accountRepository.findById(account.getId()).orElseThrow();
    }
}
