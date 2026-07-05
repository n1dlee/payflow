package com.payflow.service;

import com.payflow.entity.Transaction;

public record TransferResult(Transaction outgoing, Transaction incoming) {
}
