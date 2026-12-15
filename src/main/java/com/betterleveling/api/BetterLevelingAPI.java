package com.betterleveling.api;

import com.betterleveling.api.internal.ApiInstaller;
import com.betterleveling.api.internal.ProgressionViewSource;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Frozen public API; thread-safe, non-blocking reads of the committed cache. See CONTRACTS.md section 2. */
public final class BetterLevelingAPI {

    private BetterLevelingAPI() {
    }

    /** Empty when Better Leveling is not running or the player has never joined this world. */
    public static Optional<PlayerProgressionView> getProgressionView(UUID player) {
        Objects.requireNonNull(player, "player");
        ProgressionViewSource source = ApiInstaller.current();
        return source == null ? Optional.empty() : source.view(player);
    }

    public static boolean isAvailable() {
        return ApiInstaller.current() != null;
    }
}
