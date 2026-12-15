package com.betterleveling.runtime;

import com.betterleveling.integration.perks.HomeLimitHook;

import java.util.Optional;
import java.util.UUID;
import java.util.function.ToIntFunction;

/** Loaded only after the ftbessentials guard passed (§13.3). */
final class HomesWiring {

    private HomesWiring() {
    }

    static Optional<HomesWiring> create() {
        return HomeLimitHook.mixinApplied() ? Optional.of(new HomesWiring()) : Optional.empty();
    }

    void install(ToIntFunction<UUID> bonusHomes) {
        HomeLimitHook.install(bonusHomes);
    }

    void clear() {
        HomeLimitHook.clear();
    }
}
