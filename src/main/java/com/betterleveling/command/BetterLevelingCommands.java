package com.betterleveling.command;

import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.LevelingService;
import com.betterleveling.core.service.ReloadOutcome;
import com.betterleveling.ui.MenuAccess;
import com.betterleveling.ui.MenuScreen;
import com.betterleveling.ui.Menus;
import com.betterleveling.ui.ResultMessages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
//?} else {
/*import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
*///?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class BetterLevelingCommands {

    private static final Logger LOGGER = LoggerFactory.getLogger(BetterLevelingCommands.class);
    private static final MenuAccess MENU_ACCESS = (player, screen) -> Permissions.has(player, node(screen));

    private BetterLevelingCommands() {
    }

    //? if neoforge {
    public static void register(IEventBus gameBus) {
        gameBus.addListener((RegisterCommandsEvent event) -> register(event.getDispatcher()));
        gameBus.addListener((PermissionGatherEvent.Nodes event) -> Permissions.register(event));
    }
    //?} else {
    /*public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
    }
    *///?}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("level")
                .requires(source -> Permissions.has(source, Permissions.LEVEL) || mayUsePerks(source))
                .executes(context -> open(context.getSource(), MenuScreen.OVERVIEW))
                .then(literal("perks")
                        .requires(BetterLevelingCommands::mayUsePerks)
                        .then(perks("audit", false))
                        .then(perks("reconcile", true))));
        dispatcher.register(literal("today")
                .requires(source -> Permissions.has(source, Permissions.TODAY))
                .executes(context -> open(context.getSource(), MenuScreen.TODAY)));
        dispatcher.register(literal("dailies")
                .requires(source -> Permissions.has(source, Permissions.DAILIES))
                .executes(context -> open(context.getSource(), MenuScreen.DAILIES)));
        dispatcher.register(literal("wardrobe")
                .requires(source -> Permissions.has(source, Permissions.WARDROBE))
                .executes(context -> open(context.getSource(), MenuScreen.WARDROBE)));
        dispatcher.register(literal("betterleveling")
                .requires(source -> Permissions.has(source, Permissions.RELOAD))
                .then(literal("reload").executes(context -> reload(context.getSource()))));
        dispatcher.register(literal("leveladmin")
                .requires(source -> Permissions.has(source, Permissions.ADMIN))
                .then(addXp())
                .then(setLevel())
                .then(grantCosmetic())
                .then(resetDailies()));
    }

    /** Online name first, then last known name. */
    static Optional<UUID> resolve(String name, Function<String, Optional<UUID>> online,
                                  Function<String, Optional<UUID>> known) {
        return online.apply(name).or(() -> known.apply(name));
    }

    private static Permissions.Node node(MenuScreen screen) {
        return switch (screen) {
            case OVERVIEW -> Permissions.LEVEL;
            case TODAY -> Permissions.TODAY;
            case DAILIES -> Permissions.DAILIES;
            case WARDROBE -> Permissions.WARDROBE;
        };
    }

    private static boolean mayUsePerks(CommandSourceStack source) {
        return Permissions.has(source, Permissions.PERKS_SELF) || Permissions.has(source, Permissions.PERKS_OTHERS);
    }

    private static int open(CommandSourceStack source, MenuScreen screen) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return fail(source, "Only players can open this menu");
        }
        if (!Permissions.has(source, node(screen))) {
            return fail(source, "You do not have permission");
        }
        return Menus.open(player, screen, MENU_ACCESS) ? Command.SINGLE_SUCCESS : 0;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> perks(String name, boolean reconcile) {
        return literal(name)
                .executes(context -> perks(context.getSource(), Optional.empty(), reconcile))
                .then(playerArgument().executes(context ->
                        perks(context.getSource(), Optional.of(playerName(context)), reconcile)));
    }

    private static int perks(CommandSourceStack source, Optional<String> name, boolean reconcile) {
        ServerContext server = running(source).orElse(null);
        if (server == null) {
            return 0;
        }
        ServerPlayer sender = source.getPlayer();
        if (name.isEmpty() && sender == null) {
            return fail(source, "Specify a player");
        }
        Optional<UUID> target = name.isEmpty() ? Optional.of(sender.getUUID()) : resolve(server, name.get());
        boolean self = sender != null && target.map(sender.getUUID()::equals).orElse(false);
        if (!Permissions.has(source, Permissions.PERKS_OTHERS)
                && !(self && Permissions.has(source, Permissions.PERKS_SELF))) {
            return fail(source, "You do not have permission");
        }
        if (target.isEmpty()) {
            return fail(source, ResultMessages.describe(ActionResult.UNKNOWN_PLAYER));
        }
        LevelingService leveling = server.leveling();
        UUID uuid = target.get();
        String display = displayName(leveling, uuid, name.orElseGet(source::getTextName));
        CompletableFuture<PerkReport> future = reconcile ? leveling.reconcilePerks(uuid) : leveling.auditPerks(uuid);
        future.whenComplete((report, error) -> {
            if (error != null) {
                LOGGER.error("Perk command failed for {}", uuid, error);
                fail(source, ResultMessages.describe(ActionResult.FAILED));
                return;
            }
            Component text = Component.literal(String.join("\n", PerkReportText.lines(display, report)));
            source.sendSuccess(() -> text, reconcile && !self);
        });
        return Command.SINGLE_SUCCESS;
    }

    private static int reload(CommandSourceStack source) {
        ServerContext server = running(source).orElse(null);
        if (server == null) {
            return 0;
        }
        ReloadOutcome outcome = server.reload();
        if (!outcome.success()) {
            return fail(source, outcome.message());
        }
        source.sendSuccess(() -> Component.literal(outcome.message()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> addXp() {
        return literal("addxp").then(playerArgument()
                .then(argument("amount", LongArgumentType.longArg(1)).executes(context -> {
                    long amount = LongArgumentType.getLong(context, "amount");
                    return admin(context, (leveling, uuid) -> leveling.adminAddXp(uuid, amount),
                            name -> "Added " + amount + " XP to " + name);
                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setLevel() {
        return literal("setlevel").then(playerArgument()
                .then(argument("level", IntegerArgumentType.integer(1)).executes(context -> {
                    int level = IntegerArgumentType.getInteger(context, "level");
                    return admin(context, (leveling, uuid) -> leveling.adminSetLevel(uuid, level),
                            name -> "Set " + name + " to level " + level);
                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> grantCosmetic() {
        return literal("grantcosmetic").then(playerArgument()
                .then(argument("cosmeticId", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                ServerContextHolder.current().stream()
                                        .flatMap(server -> server.rules().cosmetics().all().stream())
                                        .map(CosmeticDefinition::id), builder))
                        .executes(context -> {
                            String id = StringArgumentType.getString(context, "cosmeticId");
                            return admin(context, (leveling, uuid) -> leveling.adminGrantCosmetic(uuid, id),
                                    name -> "Granted " + id + " to " + name);
                        })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> resetDailies() {
        return literal("resetdailies").then(playerArgument()
                .executes(context -> admin(context, LevelingService::adminResetDailies,
                        name -> "Reset the dailies of " + name, BetterLevelingCommands::resetDailiesFailure)));
    }

    static String resetDailiesFailure(ActionResult result, String name) {
        return result == ActionResult.ALREADY_DONE
                ? "Cannot reset the dailies of " + name + ": a reward was already paid today."
                        + " New challenges come at the next daily reset."
                : ResultMessages.describe(result);
    }

    private static int admin(CommandContext<CommandSourceStack> context,
                             BiFunction<LevelingService, UUID, CompletableFuture<ActionResult>> action,
                             Function<String, String> done) {
        return admin(context, action, done, (result, name) -> ResultMessages.describe(result));
    }

    private static int admin(CommandContext<CommandSourceStack> context,
                             BiFunction<LevelingService, UUID, CompletableFuture<ActionResult>> action,
                             Function<String, String> done, BiFunction<ActionResult, String, String> failed) {
        CommandSourceStack source = context.getSource();
        ServerContext server = running(source).orElse(null);
        if (server == null) {
            return 0;
        }
        String name = playerName(context);
        UUID uuid = resolve(server, name).orElse(null);
        if (uuid == null) {
            return fail(source, ResultMessages.describe(ActionResult.UNKNOWN_PLAYER));
        }
        String display = displayName(server.leveling(), uuid, name);
        action.apply(server.leveling(), uuid).whenComplete((result, error) -> {
            if (error != null) {
                LOGGER.error("Admin command failed for {}", uuid, error);
                fail(source, ResultMessages.describe(ActionResult.FAILED));
            } else if (result == ActionResult.SUCCESS) {
                source.sendSuccess(() -> Component.literal(done.apply(display)), true);
            } else {
                fail(source, failed.apply(result, display));
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> playerArgument() {
        return argument("player", StringArgumentType.word())
                .suggests((context, builder) ->
                        SharedSuggestionProvider.suggest(context.getSource().getOnlinePlayerNames(), builder));
    }

    private static String playerName(CommandContext<CommandSourceStack> context) {
        return StringArgumentType.getString(context, "player");
    }

    private static Optional<UUID> resolve(ServerContext server, String name) {
        return resolve(name,
                online -> Optional.ofNullable(server.server().getPlayerList().getPlayerByName(online))
                        .map(ServerPlayer::getUUID),
                server.leveling()::findPlayer);
    }

    private static String displayName(LevelingService leveling, UUID uuid, String fallback) {
        return leveling.snapshot(uuid).map(s -> s.progression().lastKnownName()).orElse(fallback);
    }

    private static Optional<ServerContext> running(CommandSourceStack source) {
        Optional<ServerContext> server = ServerContextHolder.current();
        if (server.isEmpty()) {
            fail(source, ResultMessages.UNAVAILABLE);
        }
        return server;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
