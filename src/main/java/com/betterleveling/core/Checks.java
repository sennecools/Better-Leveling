package com.betterleveling.core;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Shared argument validation used by core record constructors. */
public final class Checks {

    public static final Pattern ID = Pattern.compile("[a-z0-9_.-]{1,48}");
    public static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}");

    private Checks() {
    }

    public static String id(String value, String name) {
        Objects.requireNonNull(value, name);
        if (!ID.matcher(value).matches()) {
            throw new IllegalArgumentException(name + " must match " + ID.pattern() + ": " + value);
        }
        return value;
    }

    public static String resourceId(String value, String name) {
        Objects.requireNonNull(value, name);
        if (!RESOURCE_ID.matcher(value).matches()) {
            throw new IllegalArgumentException(name + " must be a namespaced id: " + value);
        }
        return value;
    }

    /** A namespaced id or the wildcard {@code "*"}. */
    public static String target(String value, String name) {
        Objects.requireNonNull(value, name);
        return "*".equals(value) ? value : resourceId(value, name);
    }

    public static String notBlank(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public static int nonNegative(int value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must not be negative: " + value);
        }
        return value;
    }

    public static long nonNegative(long value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must not be negative: " + value);
        }
        return value;
    }

    public static int positive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }

    public static long positive(long value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }

    public static int range(int value, int min, int max, String name) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(name + " must be in [" + min + ", " + max + "]: " + value);
        }
        return value;
    }

    public static List<Integer> rgbList(List<Integer> values, String name) {
        List<Integer> copy = List.copyOf(values);
        for (Integer rgb : copy) {
            range(rgb, 0, 0xFFFFFF, name);
        }
        return copy;
    }

    public static UUID uuid(UUID value, String name) {
        return Objects.requireNonNull(value, name);
    }

    public static <T> void unique(Collection<T> values, String name) {
        if (new HashSet<>(values).size() != values.size()) {
            throw new IllegalArgumentException(name + " contains duplicates");
        }
    }
}
