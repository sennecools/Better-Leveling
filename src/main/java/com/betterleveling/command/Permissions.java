package com.betterleveling.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.util.List;

/** NeoForge permission nodes; non-player sources (console, functions) need vanilla level 2. */
public final class Permissions {

    private static final String MOD_ID = "betterleveling";
    private static final int OP_LEVEL = 2;

    public static final PermissionNode<Boolean> LEVEL = everyone("level");
    public static final PermissionNode<Boolean> DAILIES = everyone("dailies");
    public static final PermissionNode<Boolean> WARDROBE = everyone("wardrobe");
    public static final PermissionNode<Boolean> PERKS_SELF = everyone("perks.self");
    public static final PermissionNode<Boolean> PERKS_OTHERS = operators("perks.others");
    public static final PermissionNode<Boolean> ADMIN = operators("admin");
    public static final PermissionNode<Boolean> RELOAD = operators("reload");

    private Permissions() {
    }

    static List<PermissionNode<Boolean>> all() {
        return List.of(LEVEL, DAILIES, WARDROBE, PERKS_SELF, PERKS_OTHERS, ADMIN, RELOAD);
    }

    static boolean has(ServerPlayer player, PermissionNode<Boolean> node) {
        return PermissionAPI.getPermission(player, node);
    }

    static boolean has(CommandSourceStack source, PermissionNode<Boolean> node) {
        return source.getEntity() instanceof ServerPlayer player ? has(player, node) : source.hasPermission(OP_LEVEL);
    }

    private static PermissionNode<Boolean> everyone(String name) {
        return new PermissionNode<>(MOD_ID, name, PermissionTypes.BOOLEAN, (player, uuid, context) -> true);
    }

    private static PermissionNode<Boolean> operators(String name) {
        return new PermissionNode<>(MOD_ID, name, PermissionTypes.BOOLEAN,
                (player, uuid, context) -> player != null && player.hasPermissions(OP_LEVEL));
    }
}
