package com.betterleveling.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
//? if neoforge {
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
//?}

/** Permission nodes; non-player sources (console, functions) need vanilla level 2. */
public final class Permissions {

    //? if neoforge {
    private static final String MOD_ID = "betterleveling";
    //?}
    //? if <1.21.11 {
    private static final int OP_LEVEL = 2;
    //?}

    public static final Node LEVEL = everyone("level");
    public static final Node TODAY = everyone("today");
    public static final Node DAILIES = everyone("dailies");
    public static final Node WARDROBE = everyone("wardrobe");
    public static final Node PERKS_SELF = everyone("perks.self");
    public static final Node PERKS_OTHERS = operators("perks.others");
    public static final Node ADMIN = operators("admin");
    public static final Node RELOAD = operators("reload");

    public static final class Node {

        //? if neoforge {
        private final PermissionNode<Boolean> handle;
        //?} else {
        /*private final boolean operatorOnly;
        *///?}

        private Node(String name, boolean operatorOnly) {
            //? if neoforge {
            handle = new PermissionNode<>(MOD_ID, name, PermissionTypes.BOOLEAN,
                    (player, uuid, context) -> !operatorOnly || player != null && isOperator(player));
            //?} else {
            /*this.operatorOnly = operatorOnly;
            *///?}
        }
    }

    private Permissions() {
    }

    //? if neoforge {
    static void register(PermissionGatherEvent.Nodes event) {
        event.addNodes(LEVEL.handle, TODAY.handle, DAILIES.handle, WARDROBE.handle, PERKS_SELF.handle,
                PERKS_OTHERS.handle, ADMIN.handle, RELOAD.handle);
    }
    //?}

    static boolean has(ServerPlayer player, Node node) {
        //? if neoforge {
        return PermissionAPI.getPermission(player, node.handle);
        //?} else {
        /*return !node.operatorOnly || isOperator(player);
        *///?}
    }

    static boolean has(CommandSourceStack source, Node node) {
        return source.getEntity() instanceof ServerPlayer player ? has(player, node) : isOperator(source);
    }

    private static boolean isOperator(ServerPlayer player) {
        //? if >=1.21.11 {
        /*return player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        *///?} else {
        return player.hasPermissions(OP_LEVEL);
        //?}
    }

    private static boolean isOperator(CommandSourceStack source) {
        //? if >=1.21.11 {
        /*return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        *///?} else {
        return source.hasPermission(OP_LEVEL);
        //?}
    }

    private static Node everyone(String name) {
        return new Node(name, false);
    }

    private static Node operators(String name) {
        return new Node(name, true);
    }
}
