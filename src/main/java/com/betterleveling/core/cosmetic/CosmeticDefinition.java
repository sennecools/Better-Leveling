package com.betterleveling.core.cosmetic;

import com.betterleveling.core.Checks;

import java.util.List;
import java.util.Objects;

/** Catalog entry; price in SimpleEconomy minor units, 0 = not for sale; field use per category in CONTRACTS.md 7. */
public record CosmeticDefinition(String id, CosmeticCategory category, String displayName, long price,
                                 int requiredLevel, String text, List<Integer> colors, String resourceId) {

    public CosmeticDefinition {
        Checks.id(id, "id");
        Objects.requireNonNull(category, "category");
        Checks.notBlank(displayName, "displayName");
        Checks.nonNegative(price, "price");
        Checks.positive(requiredLevel, "requiredLevel");
        Objects.requireNonNull(text, "text");
        colors = Checks.rgbList(colors, "colors");
        Objects.requireNonNull(resourceId, "resourceId");
        switch (category) {
            case TITLE -> {
                Checks.notBlank(text, "text");
                requireColors(colors, 1);
                requireNoResource(resourceId);
            }
            case BADGE -> {
                Checks.notBlank(text, "text");
                if (text.codePointCount(0, text.length()) > 4) {
                    throw new IllegalArgumentException("badge text must be at most 4 code points");
                }
                requireColors(colors, 1);
                requireNoResource(resourceId);
            }
            case NAME_GRADIENT -> {
                requireColors(colors, 1);
                requireNoText(text);
                requireNoResource(resourceId);
            }
            case TRAIL -> {
                Checks.resourceId(resourceId, "resourceId");
                requireNoText(text);
            }
            case JOIN_MESSAGE, LEAVE_MESSAGE, DEATH_MESSAGE -> {
                if (!text.contains("{player}")) {
                    throw new IllegalArgumentException(category + " text must contain {player}");
                }
                requireNoResource(resourceId);
            }
            case LEVEL_UP_EFFECT -> {
                Checks.resourceId(resourceId, "resourceId");
                requireNoText(text);
            }
        }
    }

    public boolean forSale() {
        return price > 0;
    }

    private static void requireColors(List<Integer> colors, int min) {
        if (colors.size() < min) {
            throw new IllegalArgumentException("at least " + min + " color(s) required");
        }
    }

    private static void requireNoText(String text) {
        if (!text.isEmpty()) {
            throw new IllegalArgumentException("text must be empty for this category");
        }
    }

    private static void requireNoResource(String resourceId) {
        if (!resourceId.isEmpty()) {
            throw new IllegalArgumentException("resourceId must be empty for this category");
        }
    }
}
