package com.github.aliandr13.zenmo.common;

/**
 * Thrown when a write would violate a unique constraint (e.g. a duplicate name). Mapped to 409 Conflict with the
 * exception message.
 */
public class ConflictException extends RuntimeException {
    /**
     * Constructor.
     */
    public ConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
