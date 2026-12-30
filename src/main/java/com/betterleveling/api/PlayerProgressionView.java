package com.betterleveling.api;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Immutable committed snapshot of one player's progression and equipped display cosmetics. */
public record PlayerProgressionView(
        UUID uuid,
        int level,
        long xp,
        long xpForNextLevel,
        int star,
        String starIcon,
        Optional<String> title,
        Optional<String> badge,
        List<Integer> nameGradientRgb,
        String formattedStar,
        List<Integer> namePlateRgb) {

    public PlayerProgressionView {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(starIcon, "starIcon");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(badge, "badge");
        Objects.requireNonNull(formattedStar, "formattedStar");
        if (level < 1) {
            throw new IllegalArgumentException("level must be >= 1: " + level);
        }
        if (xp < 0 || xpForNextLevel < 0 || star < 0) {
            throw new IllegalArgumentException("xp, xpForNextLevel and star must not be negative");
        }
        nameGradientRgb = rgbCopy(nameGradientRgb);
        namePlateRgb = rgbCopy(namePlateRgb);
        if (!namePlateRgb.isEmpty() && namePlateRgb.size() != 2) {
            throw new IllegalArgumentException("namePlateRgb must be empty or hold 2 colours: " + namePlateRgb);
        }
    }

    public PlayerProgressionView(UUID uuid, int level, long xp, long xpForNextLevel, int star, String starIcon,
                                 Optional<String> title, Optional<String> badge, List<Integer> nameGradientRgb,
                                 String formattedStar) {
        this(uuid, level, xp, xpForNextLevel, star, starIcon, title, badge, nameGradientRgb, formattedStar,
                List.of());
    }

    private static List<Integer> rgbCopy(List<Integer> colors) {
        List<Integer> copy = List.copyOf(colors);
        for (int rgb : copy) {
            if (rgb < 0 || rgb > 0xFFFFFF) {
                throw new IllegalArgumentException("rgb out of range: " + rgb);
            }
        }
        return copy;
    }
}
