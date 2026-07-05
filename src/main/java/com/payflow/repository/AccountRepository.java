package com.payflow.repository;

import com.payflow.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByAccountNumber(String accountNumber);

    // Fixes the N+1 from Мина №10: one query with a JOIN FETCH (driven by the
    // entity graph) instead of one query per account's transactions collection.
    @EntityGraph(attributePaths = "transactions")
    @Query("SELECT a FROM Account a")
    List<Account> findAllWithTransactions();

    // SELECT ... FOR UPDATE: the row stays locked until the transaction commits,
    // so a second concurrent call blocks instead of racing. This is the
    // pessimistic alternative to @Version for Мина №11.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);
}
