package com.github.aliandr13.zenmo.transaction.dto;

import com.github.aliandr13.zenmo.transaction.Transaction;
import com.github.aliandr13.zenmo.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response DTO for a transaction.
 */
public record TransactionResponse(
        UUID id,
        UUID accountId,
        UUID categoryId,
        LocalDate transactionDate,
        LocalDate postDate,
        BigDecimal amount,
        String currency,
        String description,
        String merchant,
        TransactionStatus status,
        Instant createdAt
) {
    /**
     * Builds a response from an entity.
     */
    public static TransactionResponse from(Transaction t) {
        return new TransactionResponse(
                t.getId(),
                t.getAccountId(),
                t.getCategoryId(),
                t.getTransactionDate(),
                t.getPostDate(),
                t.getAmount(),
                t.getCurrency(),
                t.getDescription(),
                t.getMerchant(),
                t.getStatus(),
                t.getCreatedAt()
        );
    }
}
