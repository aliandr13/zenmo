package com.github.aliandr13.zenmo.transfer.dto;

import com.github.aliandr13.zenmo.transaction.TransactionStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Request DTO for creating or updating a transfer of {@code amount} from one account to another of the same
 * currency. The currency is taken from the accounts; both sides share the status and dates.
 */
public record TransferRequest(
        @NotNull UUID fromAccountId,
        @NotNull UUID toAccountId,
        // NUMERIC(19, 2): more decimals would be rounded in the legs but not in the balance update.
        @NotNull @Positive
        @Digits(integer = 17, fraction = 2, message = "must have at most 2 decimal places")
        BigDecimal amount,
        @NotNull LocalDate transactionDate,
        LocalDate postDate,
        @Size(max = 500) String description,
        @NotNull TransactionStatus status
) {
}
