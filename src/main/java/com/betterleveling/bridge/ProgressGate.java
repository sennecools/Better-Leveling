package com.betterleveling.bridge;

import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Optional;

/** CONTRACTS.md §13.4: only survival and adventure earn XP and daily progress; other modes get a visible notice. */
public final class ProgressGate {

    private ProgressGate() {
    }

    public static boolean counts(ServerPlayer player) {
        return pausedNotice(player).isEmpty();
    }

    public static Optional<String> pausedNotice(ServerPlayer player) {
        return pausedNotice(player.gameMode.getGameModeForPlayer().getSerializedName());
    }

    /** Empty when the game mode counts, else the line shown in the dailies menu and boss bar. */
    public static Optional<String> pausedNotice(String gameMode) {
        String mode = gameMode.toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "survival", "adventure" -> Optional.empty();
            default -> Optional.of("Progress paused: " + Character.toUpperCase(mode.charAt(0)) + mode.substring(1)
                    + " mode");
        };
    }
}
