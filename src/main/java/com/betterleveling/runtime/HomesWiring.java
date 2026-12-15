package com.betterleveling.runtime;

import com.betterleveling.integration.perks.HomeLimitHook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.ToIntFunction;

/** Loaded only after the ftbessentials guard passed (§13.3). */
final class HomesWiring {

    private static final Logger LOG = LoggerFactory.getLogger(HomesWiring.class);

    static final String TARGET_CLASS = "dev.ftb.mods.ftbessentials.util.SavedTeleportManager$HomeManager";

    @FunctionalInterface
    interface ClassLoading {
        void load(String name) throws ClassNotFoundException;
    }

    private HomesWiring() {
    }

    static Optional<HomesWiring> create() {
        ClassLoader loader = HomesWiring.class.getClassLoader();
        return create(name -> Class.forName(name, false, loader), HomeLimitHook::mixinApplied);
    }

    /** Loads the target first: the mixin (and its postApply) only runs when HomeManager is defined, normally on first player data. */
    static Optional<HomesWiring> create(ClassLoading classLoading, BooleanSupplier mixinApplied) {
        try {
            classLoading.load(TARGET_CLASS);
        } catch (ClassNotFoundException e) {
            LOG.warn("Better Leveling: FTB Essentials {} not found; home bonus inactive", TARGET_CLASS);
            return Optional.empty();
        }
        return mixinApplied.getAsBoolean() ? Optional.of(new HomesWiring()) : Optional.empty();
    }

    void install(ToIntFunction<UUID> bonusHomes) {
        HomeLimitHook.install(bonusHomes);
    }

    void clear() {
        HomeLimitHook.clear();
    }
}
