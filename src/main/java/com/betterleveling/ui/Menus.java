package com.betterleveling.ui;

import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.ServerContextHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

public final class Menus {

    private Menus() {
    }

    /** Main thread only; false (with a chat message) when the screen cannot be shown. */
    public static boolean open(ServerPlayer player, MenuScreen screen, MenuAccess access) {
        ServerContext context = ServerContextHolder.current().orElse(null);
        if (context == null) {
            player.sendSystemMessage(Icons.text(ResultMessages.UNAVAILABLE, Icons.RED));
            return false;
        }
        if (context.leveling().snapshot(player.getUUID()).isEmpty()) {
            player.sendSystemMessage(Icons.text("Your level data is still loading", Icons.RED));
            return false;
        }
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) -> {
            ReadOnlyMenu menu = switch (screen) {
                case OVERVIEW -> new OverviewMenu(containerId, inventory, context, player, access);
                case TODAY -> new TodayMenu(containerId, inventory, context, player, access);
                case DAILIES -> new DailiesMenu(containerId, inventory, context, player, access);
                case WARDROBE -> new WardrobeMenu(containerId, inventory, context, player, access);
            };
            menu.render();
            return menu;
        }, Component.literal(screen.title())));
        return true;
    }
}
