package com.betterleveling.core.storage;

import java.util.Objects;

/** Thrown by repositories and used to fail transaction futures. */
public final class StorageException extends RuntimeException {

    public enum Kind {
        /** Queue full; nothing was executed. */
        BUSY,
        /** Not OPEN (closing, closed or failed); nothing was executed. */
        UNAVAILABLE,
        /** Rolled back because of an I/O or SQL error. */
        FAILED,
        /** Rolled back because a key or foreign-key constraint was violated: a programming error. */
        CONSTRAINT
    }

    private static final long serialVersionUID = 1L;

    private final Kind kind;

    public StorageException(Kind kind, String message) {
        super(message);
        this.kind = Objects.requireNonNull(kind, "kind");
    }

    public StorageException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = Objects.requireNonNull(kind, "kind");
    }

    public Kind kind() {
        return kind;
    }
}
