package com.github.aliandr13.zenmo.transfer.dto;

import com.github.aliandr13.zenmo.transaction.Transaction;
import com.github.aliandr13.zenmo.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for a transfer. {@code amount} is positive. If one of the two accounts was deleted (which deletes its
 * leg), its account and transaction ids are {@code null}.
 */
public record TransferResponse(
        UUID id,
        UUID fromAccountId,
        UUID toAccountId,
        UUID outTransactionId,
        UUID inTransactionId,
        BigDecimal amount,
        String currency,
        LocalDate transactionDate,
        LocalDate postDate,
        String description,
        TransactionStatus status,
        Instant createdAt
) {
    /**
     * Builds a response from the legs of a transfer (one or two; the outgoing leg has a negative amount).
     */
    public static TransferResponse from(UUID transferId, List<Transaction> legs) {
        Transaction out = legs.stream().filter(t -> t.getAmount().signum() < 0).findFirst().orElse(null);
        Transaction in = legs.stream().filter(t -> t.getAmount().signum() > 0).findFirst().orElse(null);
        Transaction any = legs.getFirst();
        return new TransferResponse(
                transferId,
                out == null ? null : out.getAccountId(),
                in == null ? null : in.getAccountId(),
                out == null ? null : out.getId(),
                in == null ? null : in.getId(),
                any.getAmount().abs(),
                any.getCurrency(),
                any.getTransactionDate(),
                any.getPostDate(),
                any.getDescription(),
                any.getStatus(),
                any.getCreatedAt()
        );
    }
}
