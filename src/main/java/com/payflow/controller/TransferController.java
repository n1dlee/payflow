package com.payflow.controller;

import com.payflow.dto.TransferRequest;
import com.payflow.dto.TransferResponse;
import com.payflow.mapper.TransactionMapper;
import com.payflow.service.AccountService;
import com.payflow.service.TransferResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final AccountService accountService;

    public TransferController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> transfer(
            @Valid @RequestBody TransferRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        TransferResult result = accountService.transfer(
                request.fromAccountId(), request.toAccountId(), request.amount(), idempotencyKey);
        TransferResponse response = new TransferResponse(
                TransactionMapper.toResponse(result.outgoing()),
                TransactionMapper.toResponse(result.incoming())
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
