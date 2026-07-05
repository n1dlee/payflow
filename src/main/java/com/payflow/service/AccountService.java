package com.payflow.service;

import com.payflow.dto.AccountCreateRequest;
import com.payflow.entity.Account;
import com.payflow.entity.AccountStatus;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import com.payflow.entity.TransactionType;
import com.payflow.entity.User;
import com.payflow.entity.UserStatus;
import com.payflow.exception.AccountFrozenException;
import com.payflow.exception.DailyLimitExceededException;
import com.payflow.exception.InsufficientFundsException;
import com.payflow.exception.InvalidAmountException;
import com.payflow.exception.ResourceNotFoundException;
import com.payflow.exception.UserNotVerifiedException;
import com.payflow.repository.AccountRepository;
import com.payflow.repository.TransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    // Stretch business rule from the spec: no more than 10,000,000 UZS
    // withdrawn from a single account per calendar day (UTC).
    private static final BigDecimal DAILY_WITHDRAWAL_LIMIT = new BigDecimal("10000000.00");

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final UserService userService;

    public AccountService(AccountRepository accountRepository, TransactionRepository transactionRepository,
                           UserService userService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.userService = userService;
    }

    @Transactional
    public Account open(AccountCreateRequest request) {
        User user = userService.getByIdOrThrow(request.userId());
        if (user.getStatus() != UserStatus.VERIFIED) {
            throw new UserNotVerifiedException("User " + user.getId() + " must be VERIFIED to open an account");
        }
        Account account = new Account(user, generateAccountNumber(), request.currency());
        return accountRepository.save(account);
    }

    @Transactional(readOnly = true)
    public Account getByIdOrThrow(Long id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + id + " not found"));
    }

    @Transactional
    public Account freeze(Long id) {
        Account account = getByIdOrThrow(id);
        account.freeze();
        return account;
    }

    // The balance update and the ledger insert must commit together or not at
    // all — this method being @Transactional is what makes that true. Without
    // it, a failure between the two statements would leave the balance changed
    // with no Transaction row to show for it (see Мина №7).
    @Transactional
    public Transaction deposit(Long accountId, BigDecimal amount) {
        validateAmount(amount);
        Account account = getByIdOrThrow(accountId);
        requireActive(account);
        BigDecimal newBalance = account.getBalance().add(amount);
        account.setBalance(newBalance);
        Transaction transaction = new Transaction(account, TransactionType.DEPOSIT, amount, newBalance,
                TransactionStatus.COMPLETED, UUID.randomUUID(), null, null);
        return transactionRepository.save(transaction);
    }

    // Idempotency-Key handling (Мина №12): a client that times out waiting for a
    // response has no way to know whether the withdrawal actually happened, so
    // it retries with the same key. Looking the key up first and short-circuiting
    // means the retry replays the original result instead of withdrawing twice.
    // This check-then-act is safe for the sequential retry-after-timeout case
    // this mine targets; it is not a substitute for the row locking in Мина №11
    // if two requests with the same key could arrive at the exact same instant.
    @Transactional
    public Transaction withdraw(Long accountId, BigDecimal amount, String idempotencyKey) {
        Transaction existing = findByIdempotencyKey(idempotencyKey);
        if (existing != null) {
            return existing;
        }
        validateAmount(amount);
        Account account = getByIdOrThrow(accountId);
        requireActive(account);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Account " + accountId + " has insufficient funds for a withdrawal of " + amount);
        }
        enforceDailyWithdrawalLimit(accountId, amount);
        BigDecimal newBalance = account.getBalance().subtract(amount);
        account.setBalance(newBalance);
        Transaction transaction = new Transaction(account, TransactionType.WITHDRAWAL, amount, newBalance,
                TransactionStatus.COMPLETED, UUID.randomUUID(), null, idempotencyKey);
        return transactionRepository.save(transaction);
    }

    // Summed fresh on every call rather than cached — correctness matters more
    // than shaving one query off a withdrawal, and this is exactly the kind of
    // check that must never be stale under concurrency.
    private void enforceDailyWithdrawalLimit(Long accountId, BigDecimal amount) {
        Instant startOfDay = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endOfDay = startOfDay.plus(Duration.ofDays(1));
        BigDecimal withdrawnToday = transactionRepository.sumCompletedWithdrawalsInRange(accountId, startOfDay, endOfDay);
        if (withdrawnToday.add(amount).compareTo(DAILY_WITHDRAWAL_LIMIT) > 0) {
            throw new DailyLimitExceededException(
                    "Account " + accountId + " would exceed the daily withdrawal limit of "
                            + DAILY_WITHDRAWAL_LIMIT + " (already withdrawn today: " + withdrawnToday + ")");
        }
    }

    private Transaction findByIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return null;
        }
        return transactionRepository.findByIdempotencyKey(idempotencyKey).stream().findFirst().orElse(null);
    }

    // Pessimistic alternative to withdraw(): findByIdForUpdate takes a row lock
    // (SELECT ... FOR UPDATE) that a second concurrent transaction blocks on
    // until this one commits or rolls back. No version conflicts are possible —
    // callers are simply serialized — at the cost of every withdrawal on the
    // same account waiting in line instead of running concurrently.
    @Transactional
    public Transaction withdrawPessimistic(Long accountId, BigDecimal amount) {
        validateAmount(amount);
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " not found"));
        requireActive(account);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Account " + accountId + " has insufficient funds for a withdrawal of " + amount);
        }
        enforceDailyWithdrawalLimit(accountId, amount);
        BigDecimal newBalance = account.getBalance().subtract(amount);
        account.setBalance(newBalance);
        Transaction transaction = new Transaction(account, TransactionType.WITHDRAWAL, amount, newBalance,
                TransactionStatus.COMPLETED, UUID.randomUUID(), null, null);
        return transactionRepository.save(transaction);
    }

    // Both legs — debiting `from`, crediting `to`, and both ledger rows — commit
    // or roll back as one unit. Without @Transactional here, a failure between
    // the debit and the credit would leave money deducted from `from` with
    // nowhere for it to land (see Мина №9).
    @Transactional
    public TransferResult transfer(Long fromAccountId, Long toAccountId, BigDecimal amount, String idempotencyKey) {
        if (idempotencyKey != null) {
            List<Transaction> existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
            if (!existing.isEmpty()) {
                return toTransferResult(existing);
            }
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException("fromAccountId and toAccountId must be different");
        }
        validateAmount(amount);
        Account from = getByIdOrThrow(fromAccountId);
        Account to = getByIdOrThrow(toAccountId);
        requireActive(from);
        requireActive(to);
        if (from.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Account " + fromAccountId + " has insufficient funds for a transfer of " + amount);
        }

        BigDecimal fromNewBalance = from.getBalance().subtract(amount);
        BigDecimal toNewBalance = to.getBalance().add(amount);
        from.setBalance(fromNewBalance);
        to.setBalance(toNewBalance);

        Transaction outgoing = new Transaction(from, TransactionType.TRANSFER_OUT, amount, fromNewBalance,
                TransactionStatus.COMPLETED, UUID.randomUUID(), to.getAccountNumber(), idempotencyKey);
        Transaction incoming = new Transaction(to, TransactionType.TRANSFER_IN, amount, toNewBalance,
                TransactionStatus.COMPLETED, UUID.randomUUID(), from.getAccountNumber(), idempotencyKey);
        transactionRepository.save(outgoing);
        transactionRepository.save(incoming);

        return new TransferResult(outgoing, incoming);
    }

    private TransferResult toTransferResult(List<Transaction> pair) {
        Transaction outgoing = pair.stream().filter(t -> t.getType() == TransactionType.TRANSFER_OUT).findFirst()
                .orElseThrow(() -> new IllegalStateException("Idempotency key is missing its TRANSFER_OUT row"));
        Transaction incoming = pair.stream().filter(t -> t.getType() == TransactionType.TRANSFER_IN).findFirst()
                .orElseThrow(() -> new IllegalStateException("Idempotency key is missing its TRANSFER_IN row"));
        return new TransferResult(outgoing, incoming);
    }

    // Defense in depth: @DecimalMin on the request DTO already rejects amount <= 0
    // at the HTTP boundary, but a service method should never trust that every
    // caller went through that DTO (e.g. a future internal/batch caller).
    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("amount must be positive");
        }
    }

    private void requireActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountFrozenException(
                    "Account " + account.getId() + " is " + account.getStatus() + ", not ACTIVE");
        }
    }

    @Transactional(readOnly = true)
    public Page<Transaction> getTransactions(Long accountId, Pageable pageable) {
        getByIdOrThrow(accountId);
        return transactionRepository.findByAccountId(accountId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Transaction> getStatement(Long accountId, Instant from, Instant to, Pageable pageable) {
        getByIdOrThrow(accountId);
        return transactionRepository.findByAccountIdAndCreatedAtBetween(accountId, from, to, pageable);
    }

    private String generateAccountNumber() {
        return "PF-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
