package com.payflow.controller;

import com.payflow.dto.AccountCreateRequest;
import com.payflow.dto.AccountResponse;
import com.payflow.dto.AmountRequest;
import com.payflow.dto.TransactionResponse;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.mapper.AccountMapper;
import com.payflow.mapper.TransactionMapper;
import com.payflow.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody AccountCreateRequest request) {
        Account account = accountService.open(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(AccountMapper.toResponse(account));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getById(@PathVariable Long id) {
        Account account = accountService.getByIdOrThrow(id);
        return ResponseEntity.ok(AccountMapper.toResponse(account));
    }

    @PatchMapping("/{id}/freeze")
    public ResponseEntity<AccountResponse> freeze(@PathVariable Long id) {
        Account account = accountService.freeze(id);
        return ResponseEntity.ok(AccountMapper.toResponse(account));
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<TransactionResponse> deposit(@PathVariable Long id, @Valid @RequestBody AmountRequest request) {
        Transaction transaction = accountService.deposit(id, request.amount());
        return ResponseEntity.status(HttpStatus.CREATED).body(TransactionMapper.toResponse(transaction));
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<TransactionResponse> withdraw(
            @PathVariable Long id,
            @Valid @RequestBody AmountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Transaction transaction = accountService.withdraw(id, request.amount(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(TransactionMapper.toResponse(transaction));
    }

    @GetMapping("/{id}/transactions")
    public ResponseEntity<Page<TransactionResponse>> getTransactions(@PathVariable Long id, Pageable pageable) {
        Page<TransactionResponse> page = accountService.getTransactions(id, pageable).map(TransactionMapper::toResponse);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/{id}/statement")
    public ResponseEntity<Page<TransactionResponse>> getStatement(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            Pageable pageable) {
        Page<TransactionResponse> page = accountService.getStatement(id, from, to, pageable).map(TransactionMapper::toResponse);
        return ResponseEntity.ok(page);
    }
}
