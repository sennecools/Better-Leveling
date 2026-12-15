package com.betterleveling.core.service;

import java.util.Objects;

/** On failure the previous configuration stays active and message explains why. */
public record ReloadOutcome(boolean success, String message) {

    public ReloadOutcome {
        Objects.requireNonNull(message, "message");
    }
}
