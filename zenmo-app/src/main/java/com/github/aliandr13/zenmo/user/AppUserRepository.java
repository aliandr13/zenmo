package com.github.aliandr13.zenmo.user;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for users.
 */
public interface AppUserRepository {

    /**
     * Finds a user by email (case-insensitive).
     */
    Optional<AppUser> findByEmail(String email);

    /**
     * Finds a user by id.
     */
    Optional<AppUser> findById(UUID id);

    /**
     * Saves a user.
     *
     * @throws org.springframework.dao.DuplicateKeyException if the email is already registered
     */
    void save(AppUser user);
}
