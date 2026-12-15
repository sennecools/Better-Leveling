package com.betterleveling.integration.perks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.UUID;
import java.util.function.ToIntFunction;

/** Level home bonus read by the FTB Essentials HomeManager mixin; CONTRACTS.md section 10. */
public final class HomeLimitHook {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    private static volatile ToIntFunction<UUID> bonusHomes;
    private static volatile boolean mixinApplied;

    private HomeLimitHook() {
    }

    public static void install(ToIntFunction<UUID> bonusHomes) {
        HomeLimitHook.bonusHomes = Objects.requireNonNull(bonusHomes, "bonusHomes");
    }

    public static void clear() {
        bonusHomes = null;
    }

    public static int bonus(UUID player) {
        ToIntFunction<UUID> source = bonusHomes;
        if (source == null || player == null) {
            return 0;
        }
        try {
            return Math.max(0, source.applyAsInt(player));
        } catch (RuntimeException e) {
            LOG.warn("Home bonus lookup for {} failed", player, e);
            return 0;
        }
    }

    public static boolean mixinApplied() {
        return mixinApplied;
    }

    /** Called only by com.betterleveling.mixin.BetterLevelingMixinPlugin after verifying the injection. */
    public static void markMixinApplied() {
        mixinApplied = true;
    }
}
