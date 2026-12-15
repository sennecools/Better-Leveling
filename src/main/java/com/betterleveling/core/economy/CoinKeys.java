package com.betterleveling.core.economy;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** The only place idempotency keys are built; registry in CONTRACTS.md section 9. */
public final class CoinKeys {

    public static final Pattern KEY = Pattern.compile("[A-Za-z0-9._:/-]{1,120}");
    private static final String PREFIX = "betterleveling:";

    private CoinKeys() {
    }

    public static String milestone(UUID player, int level) {
        return PREFIX + "milestone:" + player + ":" + level;
    }

    public static String challenge(UUID player, LocalDate day, int slot) {
        return PREFIX + "challenge:" + player + ":" + day + ":" + slot;
    }

    public static String purchase(UUID requestId) {
        return PREFIX + "purchase:" + requestId;
    }

    public static String refund(String originalKey) {
        return validate(validate(originalKey) + ":refund");
    }

    public static String validate(String key) {
        Objects.requireNonNull(key, "key");
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("invalid idempotency key: " + key);
        }
        return key;
    }
}
