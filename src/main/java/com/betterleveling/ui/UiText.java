package com.betterleveling.ui;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

final class UiText {

    private static final int BAR_WIDTH = 20;

    private UiText() {
    }

    static String label(Enum<?> value) {
        String words = value.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static String progressBar(long value, long required) {
        long clamped = required <= 0 ? 0 : Math.max(0, Math.min(value, required));
        int filled = required <= 0 ? BAR_WIDTH : (int) ((double) clamped / required * BAR_WIDTH);
        int percent = required <= 0 ? 100 : (int) ((double) clamped / required * 100);
        return "|".repeat(filled) + ".".repeat(BAR_WIDTH - filled) + " " + percent + "%";
    }

    static String toNextStar(int level, int star, int levelsPerStar, int maxStar) {
        if (star >= maxStar) {
            return "Maximum star reached";
        }
        int levels = (star + 1) * levelsPerStar - level;
        return "Next star in " + levels + (levels == 1 ? " level" : " levels");
    }

    static String untilReset(Instant now, ZoneId zone) {
        Instant next = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant();
        long minutes = Math.ceilDiv(Duration.between(now, next).toSeconds(), 60);
        return minutes / 60 + "h " + minutes % 60 + "m";
    }
}
