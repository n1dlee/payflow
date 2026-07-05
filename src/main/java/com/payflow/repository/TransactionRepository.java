package com.payflow.repository;

import com.payflow.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByReference(UUID reference);

    Page<Transaction> findByAccountId(Long accountId, Pageable pageable);

    Page<Transaction> findByAccountIdAndCreatedAtBetween(Long accountId, Instant from, Instant to, Pageable pageable);

    List<Transaction> findByCreatedAtBetween(Instant from, Instant to);

    // Withdraw stamps exactly one row per key; transfer stamps two (out + in).
    List<Transaction> findByIdempotencyKey(String idempotencyKey);

    // Summed in the database rather than pulling every row into memory — the
    // daily-limit check runs on every withdrawal, so it should stay cheap even
    // for an account with a long history.
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t " +
            "WHERE t.account.id = :accountId AND t.type = 'WITHDRAWAL' AND t.status = 'COMPLETED' " +
            "AND t.createdAt >= :startOfDay AND t.createdAt < :endOfDay")
    BigDecimal sumCompletedWithdrawalsInRange(@Param("accountId") Long accountId,
                                               @Param("startOfDay") Instant startOfDay,
                                               @Param("endOfDay") Instant endOfDay);
}
