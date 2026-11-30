package com.github.aliandr13.zenmo.transaction;

import com.github.aliandr13.zenmo.account.Account;
import com.github.aliandr13.zenmo.common.NotFoundException;
import com.github.aliandr13.zenmo.repository.AccountRepository;
import com.github.aliandr13.zenmo.repository.CategoryRepository;
import com.github.aliandr13.zenmo.security.AuthFacade;
import com.github.aliandr13.zenmo.security.CurrentUser;
import com.github.aliandr13.zenmo.transaction.dto.TxnRequest;
import com.github.aliandr13.zenmo.transaction.dto.TxnResponse;
import com.github.aliandr13.zenmo.utils.StringUtils;
import com.github.aliandr13.zenmo.utils.UuidUtils;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for transaction operations.
 */
@Slf4j
@Service
public class TxnService {

    private final TxnRepository txnRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final AuthFacade authFacade;

    /**
     * Constructor.
     */
    public TxnService(
            TxnRepository txnRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            AuthFacade authFacade) {
        this.txnRepository = txnRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.authFacade = authFacade;
    }

    /**
     * Returns a page of transactions for the current user, optionally filtered.
     */
    @Transactional(readOnly = true)
    public Page<TxnResponse> list(
            Optional<UUID> accountId,
            Optional<LocalDate> fromDate,
            Optional<LocalDate> toDate,
            Pageable pageable) {
        CurrentUser user = authFacade.currentUser();
        if (accountId.isPresent()) {
            if (!accountRepository.existsByIdAndUserId(accountId.get(), user.userId())) {
                throw new NotFoundException("Account not found");
            }
            return txnRepository
                    .findByUserIdAndAccountIdOrderByTransactionDateDescCreatedAtDesc(
                            user.userId(), accountId.get(), pageable)
                    .map(TxnResponse::from);
        }
        if (fromDate.isPresent() && toDate.isPresent()) {
            return txnRepository
                    .findByUserIdAndTransactionDateBetweenOrderByTransactionDateDescCreatedAtDesc(
                            user.userId(), fromDate.get(), toDate.get(), pageable)
                    .map(TxnResponse::from);
        }
        return txnRepository
                .findByUserIdOrderByTransactionDateDescCreatedAtDesc(user.userId(), pageable)
                .map(TxnResponse::from);
    }

    /**
     * Returns a single transaction by id for the current user.
     */
    @Transactional(readOnly = true)
    public TxnResponse get(UUID id) {
        CurrentUser user = authFacade.currentUser();
        Txn txn = txnRepository
                .findByIdAndUserId(id, user.userId())
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        return TxnResponse.from(txn);
    }

    /**
     * Creates a new transaction for the current user.
     *
     * <p>A {@link TransactionStatus#POSTED} transaction adds its signed amount to the account's current
     * balance (negative = money out, positive = money in). A pending transaction leaves the balance as is.
     */
    @Transactional
    public TxnResponse create(TxnRequest request) {
        CurrentUser user = authFacade.currentUser();
        validate("create", null, request, user);
        Txn txn = toTxn(UuidUtils.uuidV7(), user.userId(), request, Instant.now());
        txnRepository.save(txn);
        applyBalance(txn, txn.getAmount());
        log.info("Transaction created: id={}, user={}, account={}, status={}, postDate={}, balanceAdjusted={}",
                txn.getId(), user.userId(), txn.getAccountId(), txn.getStatus(), txn.getPostDate(),
                txn.getStatus() == TransactionStatus.POSTED);
        return TxnResponse.from(txn);
    }

    /**
     * Updates a transaction of the current user.
     *
     * <p>The balance effect of the old version is reversed (if it was {@link TransactionStatus#POSTED}) and the
     * effect of the new version is applied (if it is POSTED). This covers PENDING → POSTED, POSTED → PENDING,
     * amount changes and moving the transaction to another account.
     *
     * <p>The row is locked while it is read, so two concurrent updates of the same transaction cannot both apply
     * the same balance change.
     */
    @Transactional
    public TxnResponse update(UUID id, TxnRequest request) {
        CurrentUser user = authFacade.currentUser();
        Txn existing = txnRepository
                .findByIdAndUserIdForUpdate(id, user.userId())
                .orElseThrow(() -> rejected("update", id, user, new NotFoundException("Transaction not found")));
        validate("update", id, request, user);
        Txn updated = toTxn(id, user.userId(), request, existing.getCreatedAt());
        if (txnRepository.update(updated) == 0) {
            throw rejected("update", id, user, new NotFoundException("Transaction not found"));
        }
        applyBalance(existing, existing.getAmount().negate());
        applyBalance(updated, updated.getAmount());
        log.info("Transaction updated: id={}, user={}, account={} -> {}, status={} -> {}, postDate={} -> {}",
                id, user.userId(), existing.getAccountId(), updated.getAccountId(),
                existing.getStatus(), updated.getStatus(), existing.getPostDate(), updated.getPostDate());
        return TxnResponse.from(updated);
    }

    /**
     * Deletes a transaction by id for the current user.
     *
     * <p>Deleting a {@link TransactionStatus#POSTED} transaction reverses its effect on the account balance. The row
     * is locked while it is read, so two concurrent deletes cannot both reverse it.
     */
    @Transactional
    public void delete(UUID id) {
        CurrentUser user = authFacade.currentUser();
        Txn txn = txnRepository
                .findByIdAndUserIdForUpdate(id, user.userId())
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        if (txnRepository.deleteById(id) == 0) {
            throw new NotFoundException("Transaction not found");
        }
        applyBalance(txn, txn.getAmount().negate());
    }

    /**
     * Checks that the account (and the category, if given) exist and belong to the user, that the currency matches
     * the account, and that a POSTED transaction has a post date that is not before its transaction date.
     * Rejections are logged with the operation ({@code create}/{@code update}).
     */
    private void validate(String operation, UUID txnId, TxnRequest request, CurrentUser user) {
        Account account = accountRepository
                .findByIdAndUserId(request.accountId(), user.userId())
                .orElseThrow(() -> rejected(operation, txnId, user, new NotFoundException("Account not found")));
        if (!account.getCurrency().equalsIgnoreCase(request.currency())) {
            throw rejected(operation, txnId, user, new IllegalArgumentException(
                    "Transaction currency " + request.currency()
                            + " does not match account currency " + account.getCurrency()));
        }
        if (request.categoryId() != null
                && !categoryRepository.existsByIdAndUserId(request.categoryId(), user.userId())) {
            throw rejected(operation, txnId, user, new NotFoundException("Category not found"));
        }
        if (request.status() == TransactionStatus.POSTED && request.postDate() == null) {
            throw rejected(operation, txnId, user,
                    new IllegalArgumentException("Posted date is required when status is POSTED"));
        }
        // Only checked for POSTED: a PENDING request's postDate is discarded (see toTxn), so it can't be wrong.
        if (request.status() == TransactionStatus.POSTED && request.postDate().isBefore(request.transactionDate())) {
            throw rejected(operation, txnId, user,
                    new IllegalArgumentException("Posted date cannot be before the transaction date"));
        }
    }

    private static <E extends RuntimeException> E rejected(String operation, UUID txnId, CurrentUser user, E ex) {
        log.warn("Transaction {} rejected: id={}, user={}: {}", operation, txnId, user.userId(), ex.getMessage());
        return ex;
    }

    /**
     * Builds the transaction to store. A PENDING transaction never keeps a post date.
     */
    private static Txn toTxn(UUID id, UUID userId, TxnRequest request, Instant createdAt) {
        return new Txn(
                id,
                userId,
                request.accountId(),
                request.categoryId(),
                request.transactionDate(),
                request.status() == TransactionStatus.POSTED ? request.postDate() : null,
                request.amount(),
                request.currency(),
                StringUtils.trimToNull(request.description()),
                request.merchant(),
                request.status(),
                createdAt
        );
    }

    /**
     * Adds {@code delta} to the transaction's account balance if the transaction is POSTED.
     */
    private void applyBalance(Txn txn, BigDecimal delta) {
        if (txn.getStatus() == TransactionStatus.POSTED) {
            accountRepository.adjustBalance(txn.getAccountId(), txn.getUserId(), delta);
        }
    }
}
