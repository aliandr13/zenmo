package com.github.aliandr13.zenmo.transaction;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Repository for transactions.
 */
public interface TxnRepository {

    /**
     * Returns a page of transactions for a user, newest first.
     */
    Page<Txn> findByUserIdOrderByTransactionDateDescCreatedAtDesc(UUID userId, Pageable pageable);

    /**
     * Returns a page of transactions for a user and account, newest first.
     */
    Page<Txn> findByUserIdAndAccountIdOrderByTransactionDateDescCreatedAtDesc(
            UUID userId, UUID accountId, Pageable pageable);

    /**
     * Returns a page of transactions for a user in a date range, newest first.
     */
    Page<Txn> findByUserIdAndTransactionDateBetweenOrderByTransactionDateDescCreatedAtDesc(
            UUID userId, LocalDate from, LocalDate to, Pageable pageable);

    /**
     * Finds a transaction by id and owner user.
     */
    Optional<Txn> findByIdAndUserId(UUID id, UUID userId);

    /**
     * Like {@link #findByIdAndUserId}, but locks the row ({@code SELECT ... FOR UPDATE}) until the surrounding
     * transaction ends, so concurrent updates/deletes of the same transaction are serialized. Must be called inside
     * a transaction.
     */
    Optional<Txn> findByIdAndUserIdForUpdate(UUID id, UUID userId);

    /**
     * Returns whether a transaction exists for the given id and user.
     */
    boolean existsByIdAndUserId(UUID id, UUID userId);

    /**
     * Saves a transaction.
     */
    void save(Txn txn);

    /**
     * Updates the editable fields of an existing transaction owned by {@code txn.getUserId()}.
     * {@code id}, {@code userId} and {@code createdAt} are not changed.
     *
     * @return the number of rows updated (0 if the transaction no longer exists)
     */
    int update(Txn txn);

    /**
     * Deletes a transaction by id.
     *
     * @return the number of rows deleted (0 if the transaction no longer exists)
     */
    int deleteById(UUID id);
}
