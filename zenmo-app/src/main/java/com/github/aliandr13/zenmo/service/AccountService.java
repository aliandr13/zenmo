package com.github.aliandr13.zenmo.service;

import com.github.aliandr13.zenmo.account.Account;
import com.github.aliandr13.zenmo.account.AccountType;
import com.github.aliandr13.zenmo.account.dto.AccountRequest;
import com.github.aliandr13.zenmo.account.dto.AccountResponse;
import com.github.aliandr13.zenmo.common.ConflictException;
import com.github.aliandr13.zenmo.common.NotFoundException;
import com.github.aliandr13.zenmo.repository.AccountRepository;
import com.github.aliandr13.zenmo.security.AuthFacade;
import com.github.aliandr13.zenmo.security.CurrentUser;
import com.github.aliandr13.zenmo.transaction.TransactionRepository;
import com.github.aliandr13.zenmo.utils.StringUtils;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for account operations.
 */
@Slf4j
@Service
public class AccountService {

    private static final String DUPLICATE_NAME = "Account with this name and type already exists";

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final AuthFacade authFacade;

    /**
     * Constructor.
     */
    public AccountService(AccountRepository accountRepository, TransactionRepository transactionRepository,
                          AuthFacade authFacade) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.authFacade = authFacade;
    }

    /**
     * Returns all accounts for the current user.
     */
    @Transactional(readOnly = true)
    public List<AccountResponse> list() {
        CurrentUser user = authFacade.currentUser();
        Map<UUID, BigDecimal> pending = transactionRepository.sumPendingByAccountForUserId(user.userId());
        return accountRepository.findByUserIdOrderByCreatedDesc(user.userId())
                .stream()
                .map(a -> AccountResponse.from(a, pending.getOrDefault(a.getId(), BigDecimal.ZERO)))
                .toList();
    }

    /**
     * Returns a single account by id for the current user.
     */
    @Transactional(readOnly = true)
    public AccountResponse get(UUID id) {
        CurrentUser user = authFacade.currentUser();
        Account account = accountRepository.findByIdAndUserId(id, user.userId())
                .orElseThrow(() -> new NotFoundException("Account not found"));
        return AccountResponse.from(account, pendingTotal(user, id));
    }

    /**
     * Creates a new account for the current user. The name is trimmed before saving; a name and type the user already
     * has (case-insensitive, enforced by the database) is rejected with a {@link ConflictException}.
     */
    @Transactional
    public AccountResponse create(AccountRequest request) {
        CurrentUser user = authFacade.currentUser();
        log.info("Account create requested: type={}, currency={}", request.type(), request.currency());
        CreditSchedule schedule = creditSchedule("create", null, request);
        Account account = Account.builder()
                .id(UUID.randomUUID())
                .userId(user.userId())
                .name(StringUtils.trimToEmpty(request.name()))
                .type(request.type())
                .currency(request.currency())
                .creditLimit(request.creditLimit())
                .currentBalance(
                        request.currentBalance() != null ? request.currentBalance() : BigDecimal.ZERO)
                .statementBalance(
                        request.statementBalance() != null ? request.statementBalance() : BigDecimal.ZERO)
                .paymentDueDay(schedule.paymentDueDay())
                .closingDay(schedule.closingDay())
                .archived(false)
                .createdAt(Instant.now().truncatedTo(ChronoUnit.MICROS)) // as stored (TIMESTAMPTZ)
                .build();
        try {
            accountRepository.save(account);
        } catch (DuplicateKeyException e) {
            throw rejected("create", null, new ConflictException(DUPLICATE_NAME, e));
        }
        log.info("Account created: id={}, type={}, currency={}", account.getId(), account.getType(),
                account.getCurrency());
        // A new account has no transactions yet.
        return AccountResponse.from(account, BigDecimal.ZERO);
    }

    /**
     * Updates an existing account for the current user. The name is trimmed and checked for duplicates like on
     * {@link #create}.
     *
     * <p>The row is locked while it is read, so a POSTED transaction that changes the balance at the same moment
     * waits and is applied on top of the update instead of being overwritten by the balance read here.
     */
    @Transactional
    public AccountResponse update(UUID id, AccountRequest request) {
        CurrentUser user = authFacade.currentUser();
        log.info("Account update requested: id={}, type={}, currency={}", id, request.type(), request.currency());
        Account existing = accountRepository.findByIdAndUserIdForUpdate(id, user.userId())
                .orElseThrow(() -> rejected("update", id, new NotFoundException("Account not found")));
        CreditSchedule schedule = creditSchedule("update", id, request);
        Account merged = Account.builder()
                .id(existing.getId())
                .userId(existing.getUserId())
                .name(StringUtils.trimToEmpty(request.name()))
                .type(request.type())
                .currency(request.currency())
                .creditLimit(request.creditLimit())
                .currentBalance(
                        request.currentBalance() != null
                                ? request.currentBalance()
                                : existing.getCurrentBalance())
                .statementBalance(
                        request.statementBalance() != null
                                ? request.statementBalance()
                                : existing.getStatementBalance())
                .paymentDueDay(schedule.paymentDueDay())
                .closingDay(schedule.closingDay())
                .archived(existing.isArchived())
                .createdAt(existing.getCreatedAt())
                .build();
        int updated;
        try {
            updated = accountRepository.update(merged);
        } catch (DuplicateKeyException e) {
            throw rejected("update", id, new ConflictException(DUPLICATE_NAME, e));
        }
        if (updated == 0) {
            throw rejected("update", id, new NotFoundException("Account not found"));
        }
        log.info("Account updated: id={}, type={} -> {}, currency={} -> {}", id, existing.getType(),
                merged.getType(), existing.getCurrency(), merged.getCurrency());
        return AccountResponse.from(merged, pendingTotal(user, id));
    }

    /**
     * Deletes an account by id for the current user. Idempotent: a missing account (or one of another user) is a
     * no-op, not an error.
     */
    @Transactional
    public void delete(UUID id) {
        CurrentUser user = authFacade.currentUser();
        log.info("Account delete requested: id={}", id);
        int deleted = accountRepository.deleteByIdAndUserId(id, user.userId());
        // deleted = 0: missing or another user's account (idempotent no-op).
        log.info("Account delete done: id={}, deleted={}", id, deleted);
    }

    private BigDecimal pendingTotal(CurrentUser user, UUID accountId) {
        return transactionRepository.sumPendingByUserIdAndAccountId(user.userId(), accountId);
    }

    private record CreditSchedule(Integer paymentDueDay, Integer closingDay) {
    }

    /** {@link #resolveCreditSchedule} for a request; an invalid schedule is logged as a rejection. */
    private static CreditSchedule creditSchedule(String operation, UUID id, AccountRequest request) {
        try {
            return resolveCreditSchedule(request.type(), request.paymentDueDay(), request.closingDay());
        } catch (IllegalArgumentException e) {
            throw rejected(operation, id, e);
        }
    }

    private static <E extends RuntimeException> E rejected(String operation, UUID id, E ex) {
        log.warn("Account {} rejected: id={}: {}", operation, id, ex.getMessage());
        return ex;
    }

    /**
     * Non-CREDIT accounts must not persist statement-cycle days (DB check constraints).
     * CREDIT accounts require both fields in 1..31.
     */
    private static CreditSchedule resolveCreditSchedule(
            AccountType type, Integer paymentDueDay, Integer closingDay) {
        if (type != AccountType.CREDIT) {
            return new CreditSchedule(null, null);
        }
        if (paymentDueDay == null || closingDay == null) {
            throw new IllegalArgumentException(
                    "CREDIT accounts require paymentDueDay and closingDay (each between 1 and 31)");
        }
        if (paymentDueDay < 1
                || paymentDueDay > 31
                || closingDay < 1
                || closingDay > 31) {
            throw new IllegalArgumentException("paymentDueDay and closingDay must be between 1 and 31");
        }
        return new CreditSchedule(paymentDueDay, closingDay);
    }
}
