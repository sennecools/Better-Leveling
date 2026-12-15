package com.betterleveling.presentation;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Vanish mods hide players through broadcastToPlayer, so that is the check used here. */
final class Visibility {

    private Visibility() {
    }

    static boolean canSee(ServerPlayer viewer, ServerPlayer subject) {
        return viewer == subject || subject.broadcastToPlayer(viewer);
    }

    /** True when showing something at the player's position would reveal a hidden player. */
    static boolean concealed(MinecraftServer server, ServerPlayer subject) {
        if (subject.isInvisible() || subject.isSpectator()) {
            return true;
        }
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (!canSee(viewer, subject)) {
                return true;
            }
        }
        return false;
    }
}
