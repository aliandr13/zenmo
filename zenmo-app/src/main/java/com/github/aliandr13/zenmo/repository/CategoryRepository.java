package com.github.aliandr13.zenmo.repository;

import com.github.aliandr13.zenmo.category.Category;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for categories.
 */
public interface CategoryRepository {

    /**
     * Returns categories for a user, ordered by name.
     */
    List<Category> findByUserIdOrderByName(UUID userId);

    /**
     * Finds a category by id and owner user.
     */
    Optional<Category> findByIdAndUserId(UUID id, UUID userId);

    /**
     * Returns whether a category exists for the given id and user.
     */
    boolean existsByIdAndUserId(UUID id, UUID userId);

    /**
     * Returns whether a category with the given name exists for the user.
     */
    boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);

    /**
     * Returns whether another category (with an id other than {@code excludeId}) has the given name for the user.
     */
    boolean existsByUserIdAndNameIgnoreCaseAndIdNot(UUID userId, String name, UUID excludeId);

    /**
     * Saves a category.
     */
    void save(Category category);

    /**
     * Updates name, parent and color of an existing category owned by the category's user.
     */
    void update(Category category);

    /**
     * Deletes a category by id; the database cascades the delete to its subcategories.
     */
    void deleteById(UUID id);
}
