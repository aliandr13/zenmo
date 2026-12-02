package com.github.aliandr13.zenmo.repository;

import com.github.aliandr13.zenmo.account.Account;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for accounts.
 */
public interface AccountRepository {

    /**
     * Returns accounts for a user, newest first.
     */
    List<Account> findByUserIdOrderByCreatedDesc(UUID userId);

    /**
     * Finds an account by id and owner user.
     */
    Optional<Account> findByIdAndUserId(UUID id, UUID userId);

    /**
     * Like {@link #findByIdAndUserId}, but locks the row ({@code SELECT ... FOR UPDATE}) until the surrounding
     * transaction ends, so a concurrent balance change ({@link #adjustBalance}) waits instead of being overwritten.
     * Must be called inside a transaction.
     */
    Optional<Account> findByIdAndUserIdForUpdate(UUID id, UUID userId);

    /**
     * Saves an account.
     *
     * @throws org.springframework.dao.DuplicateKeyException if the user already has an account with this name and type
     */
    void save(Account account);

    /**
     * Updates an existing account (row must belong to the account's user).
     *
     * @return number of rows updated (0 when the account does not exist for the user)
     * @throws org.springframework.dao.DuplicateKeyException if another account of the user has this name and type
     */
    int update(Account account);

    /**
     * Atomically adds {@code delta} to the account's current balance (negative delta decreases it).
     *
     * @return number of rows updated (0 when the account does not exist for the user)
     */
    int adjustBalance(UUID id, UUID userId, BigDecimal delta);

    /**
     * Deletes an account by id if it belongs to the user.
     *
     * @return the number of rows deleted (0 if there is no such account for the user)
     */
    int deleteByIdAndUserId(UUID id, UUID userId);
}
