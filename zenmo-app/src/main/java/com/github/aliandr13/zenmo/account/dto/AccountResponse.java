package com.github.aliandr13.zenmo.account.dto;

import com.github.aliandr13.zenmo.account.Account;
import com.github.aliandr13.zenmo.account.AccountType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Response DTO for an account.
 *
 * @param pendingTotal sum of the account's PENDING transactions (0 when there are none); not part of
 *                     {@code currentBalance}, which only POSTED transactions change
 */
public record AccountResponse(UUID id,
                              String name,
                              AccountType type,
                              String currency,
                              BigDecimal creditLimit,
                              BigDecimal currentBalance,
                              BigDecimal statementBalance,
                              Integer paymentDueDay,
                              Integer closingDay,
                              boolean archived,
                              Instant createdAt,
                              BigDecimal pendingTotal) {
    /**
     * Builds a response from an entity and the sum of its PENDING transactions.
     */
    public static AccountResponse from(Account a, BigDecimal pendingTotal) {
        return new AccountResponse(a.getId(), a.getName(), a.getType(),
                a.getCurrency(), a.getCreditLimit(),
                a.getCurrentBalance(), a.getStatementBalance(),
                a.getPaymentDueDay(), a.getClosingDay(),
                a.isArchived(), a.getCreatedAt(), pendingTotal);
    }
}
