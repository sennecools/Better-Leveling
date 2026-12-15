package com.betterleveling.ui;

import net.minecraft.server.level.ServerPlayer;

/** Permission check for opening and using a screen; supplied by the command package. */
@FunctionalInterface
public interface MenuAccess {
    boolean allowed(ServerPlayer player, MenuScreen screen);
}
