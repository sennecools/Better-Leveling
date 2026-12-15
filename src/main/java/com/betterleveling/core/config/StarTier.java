package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

public record StarTier(int star, String icon, int rgb) {

    public StarTier {
        Checks.nonNegative(star, "star");
        Checks.notBlank(icon, "icon");
        Checks.range(rgb, 0, 0xFFFFFF, "rgb");
    }
}
