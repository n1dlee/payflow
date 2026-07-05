package com.payflow.service;

import com.payflow.dto.DailyVolumeResponse;
import com.payflow.dto.TopAccountResponse;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.repository.AccountRepository;
import com.payflow.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ReportService {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;

    public ReportService(TransactionRepository transactionRepository, AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public List<DailyVolumeResponse> dailyVolume(Instant from, Instant to) {
        List<Transaction> transactions = transactionRepository.findByCreatedAtBetween(from, to);

        Map<LocalDate, BigDecimal> volumeByDay = transactions.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate(),
                        Collectors.reducing(BigDecimal.ZERO, Transaction::getAmount, BigDecimal::add)));

        return volumeByDay.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new DailyVolumeResponse(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TopAccountResponse> topAccounts(int limit) {
        List<Account> accounts = accountRepository.findAllWithTransactions();
        return accounts.stream()
                .map(a -> new TopAccountResponse(a.getId(), a.getAccountNumber(), a.getTransactions().size()))
                .sorted(Comparator.comparingInt(TopAccountResponse::transactionCount).reversed())
                .limit(limit)
                .toList();
    }
}
