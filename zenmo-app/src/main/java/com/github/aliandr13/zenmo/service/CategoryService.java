package com.github.aliandr13.zenmo.service;

import com.github.aliandr13.zenmo.category.Category;
import com.github.aliandr13.zenmo.category.dto.CategoryRequest;
import com.github.aliandr13.zenmo.category.dto.CategoryResponse;
import com.github.aliandr13.zenmo.common.NotFoundException;
import com.github.aliandr13.zenmo.repository.CategoryRepository;
import com.github.aliandr13.zenmo.security.AuthFacade;
import com.github.aliandr13.zenmo.security.CurrentUser;
import com.github.aliandr13.zenmo.utils.StringUtils;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for category operations.
 */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final AuthFacade authFacade;

    /**
     * Constructor.
     */
    public CategoryService(CategoryRepository categoryRepository, AuthFacade authFacade) {
        this.categoryRepository = categoryRepository;
        this.authFacade = authFacade;
    }

    /**
     * Returns all categories for the current user.
     */
    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        CurrentUser user = authFacade.currentUser();
        return categoryRepository.findByUserIdOrderByName(user.userId())
                .stream()
                .map(CategoryResponse::from)
                .toList();
    }

    /**
     * Returns a single category by id for the current user.
     */
    @Transactional(readOnly = true)
    public CategoryResponse get(UUID id) {
        CurrentUser user = authFacade.currentUser();
        Category category = categoryRepository.findByIdAndUserId(id, user.userId())
                .orElseThrow(() -> new NotFoundException("Category not found"));
        return CategoryResponse.from(category);
    }

    /**
     * Creates a new category for the current user. The name is trimmed before the uniqueness check and save.
     */
    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        CurrentUser user = authFacade.currentUser();
        String name = StringUtils.trimToEmpty(request.name());
        validateParent(request.parentId(), null, user.userId());
        if (categoryRepository.existsByUserIdAndNameIgnoreCase(user.userId(), name)) {
            throw new IllegalArgumentException("Category with this name already exists");
        }
        Category category = new Category(
                UUID.randomUUID(),
                user.userId(),
                name,
                request.parentId(),
                request.color(),
                Instant.now()
        );
        categoryRepository.save(category);
        return CategoryResponse.from(category);
    }

    /**
     * Updates name, parent and color of a category owned by the current user. The name is trimmed before the
     * uniqueness check and save. Full replace: a {@code null} parent or color in the request clears the stored value.
     */
    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        CurrentUser user = authFacade.currentUser();
        String name = StringUtils.trimToEmpty(request.name());
        Category existing = categoryRepository.findByIdAndUserId(id, user.userId())
                .orElseThrow(() -> new NotFoundException("Category not found"));
        validateParent(request.parentId(), id, user.userId());
        if (categoryRepository.existsByUserIdAndNameIgnoreCaseAndIdNot(user.userId(), name, id)) {
            throw new IllegalArgumentException("Category with this name already exists");
        }
        Category merged = Category.builder()
                .id(existing.getId())
                .userId(existing.getUserId())
                .name(name)
                .parentId(request.parentId())
                .color(request.color())
                .createdAt(existing.getCreatedAt())
                .build();
        categoryRepository.update(merged);
        return CategoryResponse.from(merged);
    }

    /**
     * Deletes a category by id for the current user. Its subcategories (at any depth) are deleted too by the
     * {@code ON DELETE CASCADE} on {@code category.parent_id}; their transactions become uncategorized.
     */
    @Transactional
    public void delete(UUID id) {
        CurrentUser user = authFacade.currentUser();
        if (!categoryRepository.existsByIdAndUserId(id, user.userId())) {
            throw new NotFoundException("Category not found");
        }
        categoryRepository.deleteById(id);
    }

    /**
     * Ensures the parent (if any) is not the category itself and is owned by the user. A missing parent and one owned
     * by another user get the same message so category ids of other users are not disclosed.
     */
    private void validateParent(UUID parentId, UUID selfId, UUID userId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new IllegalArgumentException("Category cannot be its own parent");
        }
        if (!categoryRepository.existsByIdAndUserId(parentId, userId)) {
            throw new IllegalArgumentException("Parent category not found");
        }
    }
}
