package com.github.aliandr13.zenmo.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Transaction domain object (plain POJO).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Transaction {

    private UUID id;
    private UUID userId;
    private UUID accountId;
    private UUID categoryId;
    private LocalDate transactionDate;
    private LocalDate postDate;
    private BigDecimal amount;
    private String currency;
    private String description;
    private String merchant;
    private TransactionStatus status;
    private Instant createdAt;
    /**
     * Id shared by the two legs of a transfer between accounts; {@code null} for a regular transaction.
     */
    private UUID transferId;
    /**
     * Account of the other leg of a transfer. Read-only: filled only by the list queries (joined from the other
     * leg), {@code null} otherwise and never stored.
     */
    private UUID counterpartAccountId;
}
