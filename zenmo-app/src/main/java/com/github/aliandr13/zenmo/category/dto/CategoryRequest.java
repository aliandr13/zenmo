package com.github.aliandr13.zenmo.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for creating or updating a category.
 */
public record CategoryRequest(
        @NotBlank @Size(max = 200) String name,
        UUID parentId,
        @Pattern(regexp = CategoryRequest.COLOR_PATTERN, message = "must be a hex color like #fff or #ffffff")
        String color
) {

    /** Hex color: {@code #rgb} or {@code #rrggbb}. A missing (null) color is allowed. */
    public static final String COLOR_PATTERN = "^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$";
}
