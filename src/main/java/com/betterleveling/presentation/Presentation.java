package com.betterleveling.presentation;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.bridge.ProgressGate;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.bridge.TextGradients;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.PresentationConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.feedback.ChallengeTracker;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.feedback.FeedbackSink;
import com.betterleveling.core.service.RuleSet;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
//? if >=1.21.11 {
/*import net.minecraft.world.level.gamerules.GameRules;
*///?} else {
import net.minecraft.world.level.GameRules;
//?}
//? if neoforge {
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
//?} else {
/*import com.betterleveling.runtime.BetterLevelingRuntime;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import java.util.function.Consumer;
*///?}

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Main thread only; on NeoForge registered on the game bus by the runtime, on Fabric routed by registerFabric. */
public final class Presentation implements FeedbackSink, ChallengeTracker {

    // A state that arrives later than this belongs to something other than the login.
    private static final long JOIN_ANNOUNCE_WINDOW_TICKS = 200;
    private static final long NOT_JOINING = -1;
    private static final long BAR_REFRESH_TICKS = 20;

    private static final class Session {
        private PlayerProgressionView view;
        private Loadout loadout = Loadout.EMPTY;
        private int pendingOldLevel;
        private int pendingLevel;
        private final List<CosmeticDefinition> pendingUnlocks = new ArrayList<>();
        private final List<LevelMilestone> pendingMilestones = new ArrayList<>();
        private final Set<Integer> cardMilestones = new HashSet<>();
        private long joinedAt = NOT_JOINING;
    }

    private final MinecraftServer server;
    private final Supplier<RuleSet> rules;
    private final NoticePreferences notices;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, ServerBossEvent> bars = new HashMap<>();
    private final ActionBarAggregator actionBar = new ActionBarAggregator();
    private final ChallengeBoard challenges = new ChallengeBoard();
    private final TrailEmitter trails;
    private final TypedTitles titles = new TypedTitles();
    private boolean closed;

    public Presentation(MinecraftServer server, Supplier<RuleSet> rules) {
        this(server, rules, NoticePreferences.BETTER_UI);
    }

    Presentation(MinecraftServer server, Supplier<RuleSet> rules, NoticePreferences notices) {
        this.server = Objects.requireNonNull(server, "server");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.trails = new TrailEmitter(server, this::loadout);
    }

    public void close() {
        closed = true;
        bars.values().forEach(ServerBossEvent::removeAllPlayers);
        bars.clear();
        sessions.clear();
        actionBar.clear();
        challenges.clear();
        trails.clear();
        titles.clear();
    }

    @Override
    public void publish(Feedback feedback) {
        if (closed) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(feedback.player());
        if (player == null) {
            return;
        }
        UUID id = feedback.player();
        long tick = server.getTickCount();
        switch (feedback) {
            case Feedback.XpGained gained -> actionBar.addXp(id, tick, gained.xp());
            case Feedback.CoinsGained gained -> {
                // The reward card of a milestone already shows these coins.
                if (gained.milestone().isEmpty()
                        || !session(id).cardMilestones.remove(gained.milestone().getAsInt())) {
                    actionBar.addCoins(id, tick, gained.amount(), gained.display());
                }
            }
            case Feedback.LevelUp up -> {
                Session session = session(id);
                if (session.pendingLevel == 0) {
                    session.pendingOldLevel = up.oldLevel();
                }
                session.pendingLevel = up.newLevel();
                session.pendingMilestones.addAll(up.milestones());
            }
            case Feedback.DailyUpdated updated -> {
                challenges.update(updated.day(), tick);
                syncBar(player);
            }
            case Feedback.PlayerStateChanged changed -> stateChanged(player, changed);
            case Feedback.ChallengeCompleted completed -> challengeCompleted(player, completed.assignment());
            case Feedback.CosmeticUnlocked unlocked -> cosmeticUnlocked(player, unlocked);
        }
    }

    @Override
    public void track(UUID player, int slot) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (!closed && online != null) {
            challenges.track(player, slot, server.getTickCount());
            syncBar(online);
        }
    }

    @Override
    public void untrack(UUID player) {
        challenges.untrack(player);
        removeBar(player);
    }

    @Override
    public OptionalInt tracked(UUID player) {
        return challenges.tracked(player);
    }

    //? if neoforge {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onNameFormat(PlayerEvent.NameFormat event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            event.setDisplayname(displayName(player, event.getDisplayname()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            event.setDisplayName(tabListName(player, event.getDisplayName()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChat(ServerChatEvent event) {
        event.setMessage(chatText(event.getPlayer(), event.getMessage()));
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            playerLoggedIn(player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            playerLoggedOut(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            playerDied(player);
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        serverTick();
    }
    //?} else {
    /*public static void registerFabric(Supplier<BetterLevelingRuntime> currentRuntime) {
        Objects.requireNonNull(currentRuntime, "currentRuntime");
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                withFabric(currentRuntime, presentation -> presentation.playerLoggedIn(handler.getPlayer())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> withFabric(currentRuntime,
                        presentation -> presentation.playerLoggedOut(handler.getPlayer()))));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                withFabric(currentRuntime, presentation -> presentation.playerDied(player));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> withFabric(currentRuntime, Presentation::serverTick));
        ServerMessageDecoratorEvent.EVENT.register(ServerMessageDecoratorEvent.STYLING_PHASE, (sender, message) -> {
            BetterLevelingRuntime runtime = currentRuntime.get();
            return sender == null || runtime == null ? message : runtime.presentation().chatText(sender, message);
        });
    }

    private static void withFabric(Supplier<BetterLevelingRuntime> currentRuntime, Consumer<Presentation> action) {
        BetterLevelingRuntime runtime = currentRuntime.get();
        if (runtime != null) {
            action.accept(runtime.presentation());
        }
    }
    *///?}

    /** Decorates the base display name; returns existing unchanged when name tags are off or state is unknown. */
    private Component displayName(ServerPlayer player, Component existing) {
        Session session = sessions.get(player.getUUID());
        if (closed || session == null || session.view == null || !rules.get().config().presentation().nameTags()) {
            return existing;
        }
        Component decorated = decorate(player, session, existing);
        return NameDecor.equipped(session.loadout, rules.get().cosmetics(), CosmeticCategory.NAME_PLATE)
                .<Component>map(plate -> Component.empty()
                        .append(ChatCosmetics.plateMarker(plate.colors(), profileName(player)))
                        .append(decorated))
                .orElse(decorated);
    }

    /** The message in the sender's equipped chat color. */
    private Component chatText(ServerPlayer player, Component message) {
        Session session = sessions.get(player.getUUID());
        if (closed || session == null) {
            return message;
        }
        return NameDecor.equipped(session.loadout, rules.get().cosmetics(), CosmeticCategory.CHAT_COLOR)
                .map(color -> ChatCosmetics.tint(message, color.colors()))
                .orElse(message);
    }

    /** Decorates the tab list name; a null existing means the client would show the plain profile name. */
    private Component tabListName(ServerPlayer player, Component existing) {
        Session session = sessions.get(player.getUUID());
        if (closed || session == null || session.view == null || !rules.get().config().presentation().tabListNames()) {
            return existing;
        }
        if (existing != null) {
            return decorate(player, session, existing);
        }
        Component name = Component.literal(profileName(player));
        return PlayerTeam.formatNameForTeam(player.getTeam(), decorate(player, session, name));
    }

    public void playerLoggedIn(ServerPlayer player) {
        if (!closed) {
            session(player.getUUID()).joinedAt = server.getTickCount();
        }
    }

    public void playerLoggedOut(ServerPlayer player) {
        if (closed) {
            return;
        }
        UUID id = player.getUUID();
        if (rules.get().config().presentation().joinLeaveMessages()) {
            announce(player, CosmeticCategory.LEAVE_MESSAGE);
        }
        sessions.remove(id);
        actionBar.drop(id);
        challenges.drop(id);
        trails.remove(id);
        titles.drop(id);
        removeBar(id);
    }

    public void playerDied(ServerPlayer player) {
        if (closed || !rules.get().config().presentation().deathMessages() || !showDeathMessages(player)) {
            return;
        }
        Team team = player.getTeam();
        if (team == null || team.getDeathMessageVisibility() == Team.Visibility.ALWAYS) {
            announce(player, CosmeticCategory.DEATH_MESSAGE);
        }
    }

    public void serverTick() {
        if (closed) {
            return;
        }
        long tick = server.getTickCount();
        RuleSet current = rules.get();
        for (ActionBarAggregator.Summary summary
                : actionBar.drain(tick, current.config().presentation().actionBarAggregateTicks())) {
            showGains(summary);
        }
        challenges.expire(tick).forEach(this::removeBar);
        if (tick % BAR_REFRESH_TICKS == 0) {
            refreshBars();
        }
        trails.tick(tick, current);
        titles.tick(server);
    }

    private void stateChanged(ServerPlayer player, Feedback.PlayerStateChanged changed) {
        Session session = session(player.getUUID());
        session.view = changed.view();
        session.loadout = changed.loadout();
        trails.set(player.getUUID(), session.loadout);
        //? if neoforge {
        player.refreshDisplayName();
        player.refreshTabListName();
        //?}

        if (session.joinedAt != NOT_JOINING) {
            boolean fresh = server.getTickCount() - session.joinedAt <= JOIN_ANNOUNCE_WINDOW_TICKS;
            session.joinedAt = NOT_JOINING;
            if (fresh && rules.get().config().presentation().joinLeaveMessages()) {
                announce(player, CosmeticCategory.JOIN_MESSAGE);
            }
        }
        if (session.pendingLevel > 0) {
            levelUp(player, session, session.pendingLevel);
            session.pendingLevel = 0;
            session.pendingUnlocks.clear();
            session.pendingMilestones.clear();
        }
        syncBar(player);
    }

    private void levelUp(ServerPlayer player, Session session, int level) {
        RuleSet current = rules.get();
        PresentationConfig config = current.config().presentation();
        Optional<CosmeticDefinition> effect =
                NameDecor.equipped(session.loadout, current.cosmetics(), CosmeticCategory.LEVEL_UP_EFFECT);
        if (config.levelUpTitle() && wants(player, NoticePreferences.POPUP)) {
            List<CosmeticDefinition> unlocks = wants(player, NoticePreferences.UNLOCKS)
                    ? session.pendingUnlocks : List.of();
            Optional<LevelAnnouncement.Rewards> rewards = session.pendingMilestones.isEmpty()
                    ? Optional.empty()
                    : Optional.of(LevelAnnouncement.Rewards.of(session.pendingMilestones, ServerContextHolder.current(),
                            config.levelUpFireworks() && wants(player, NoticePreferences.EFFECTS)));
            String json = LevelAnnouncement.json(session.pendingOldLevel, level, unlocks,
                    effect.map(CosmeticDefinition::colors).orElse(List.of()), rewards);
            if (!notices.show(player, NoticePreferences.POPUP, json)) {
                titles.start(player, level, LevelAnnouncement.subtitle(unlocks));
            } else if (rewards.filter(granted -> granted.coins() > 0).isPresent()) {
                session.pendingMilestones.forEach(milestone -> session.cardMilestones.add(milestone.level()));
            }
            player.sendSystemMessage(LevelAnnouncement.chatLine(profileName(player), level));
        }
        if (config.levelUpSound() && wants(player, NoticePreferences.EFFECTS)) {
            LevelUpEffects.sound(player, effect);
        }
        if (config.levelUpFireworks() && notices.sharesFirework(player, session.loadout)) {
            LevelUpEffects.firework(server, player, effect,
                    viewer -> notices.seesFireworks(viewer, loadout(viewer.getUUID())));
        }
    }

    private Component decorate(ServerPlayer player, Session session, Component existing) {
        MutableComponent name = Component.empty();
        for (NameDecor.Segment segment : NameDecor.prefix(session.loadout, rules.get().cosmetics())) {
            name.append(TextGradients.gradient(segment.text(), segment.colors())).append(" ");
        }
        // Another mod may build its name from the already decorated display name.
        String prefix = name.getString();
        if (!prefix.isEmpty() && existing.getString().contains(prefix)) {
            return existing;
        }
        String profileName = profileName(player);
        boolean plain = existing.getString().equals(profileName);
        return name.append(plain && !session.view.nameGradientRgb().isEmpty()
                ? TextGradients.gradient(profileName, session.view.nameGradientRgb())
                : existing);
    }

    private void announce(ServerPlayer subject, CosmeticCategory category) {
        if (subject.isInvisible()) {
            return;
        }
        Optional<CosmeticDefinition> message =
                NameDecor.equipped(loadout(subject.getUUID()), rules.get().cosmetics(), category);
        if (message.isEmpty()) {
            return;
        }
        CosmeticDefinition def = message.get();
        String[] parts = def.text().split("\\{player}", -1);
        MutableComponent line = Component.empty();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                line.append(subject.getDisplayName());
            }
            line.append(def.colors().isEmpty()
                    ? Component.literal(parts[i])
                    : TextGradients.colored(parts[i], def.colors().get(0)));
        }
        server.sendSystemMessage(line);
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            boolean leaving = viewer == subject && category == CosmeticCategory.LEAVE_MESSAGE;
            if (!leaving && wants(viewer, NoticePreferences.PLAYER_MESSAGES) && Visibility.canSee(viewer, subject)) {
                viewer.sendSystemMessage(line);
            }
        }
    }

    private void challengeCompleted(ServerPlayer player, DailyAssignment assignment) {
        if (!wants(player, NoticePreferences.CHALLENGE_DONE)) {
            return;
        }
        MutableComponent line = Component.empty()
                .append(TextGradients.colored(assignment.bonus()
                        ? "Bonus challenge complete: " : "Daily challenge complete: ", 0x55FF55))
                .append(TextGradients.colored(assignment.description(), 0xFFFFFF));
        if (assignment.xpReward() > 0) {
            line.append(TextGradients.colored(" (+" + assignment.xpReward() + " XP)", 0x55FF55));
        }
        player.sendSystemMessage(line);
    }

    private void cosmeticUnlocked(ServerPlayer player, Feedback.CosmeticUnlocked unlocked) {
        // Unlocks arrive between the level-up and the state change that shows it.
        Session session = session(player.getUUID());
        if (session.pendingLevel > 0 && unlocked.source() == CosmeticSource.MILESTONE) {
            rules.get().cosmetics().find(unlocked.cosmeticId()).ifPresent(session.pendingUnlocks::add);
        }
        // A purchase or a gift from staff is always confirmed.
        if (unlocked.source() == CosmeticSource.MILESTONE && !wants(player, NoticePreferences.UNLOCKS)) {
            return;
        }
        String name = rules.get().cosmetics().find(unlocked.cosmeticId())
                .map(CosmeticDefinition::displayName)
                .orElse(unlocked.cosmeticId());
        player.sendSystemMessage(Component.empty()
                .append(TextGradients.colored("Cosmetic unlocked: ", 0xFFAA00))
                .append(TextGradients.colored(name, 0x55FFFF)));
    }

    void showGains(ActionBarAggregator.Summary summary) {
        ServerPlayer player = server.getPlayerList().getPlayer(summary.player());
        if (player == null || !wants(player, NoticePreferences.GAINS)) {
            return;
        }
        MutableComponent line = Component.empty();
        if (summary.xp() > 0) {
            line.append(TextGradients.colored("+" + summary.xp() + " XP", 0x55FF55));
        }
        if (summary.coins() > 0) {
            String coins = summary.coinDisplays().size() == 1
                    ? summary.coinDisplays().get(0)
                    : ServerContextHolder.current().map(context -> context.coins().format(summary.coins()))
                            .orElseGet(() -> Long.toString(summary.coins()));
            line.append(TextGradients.colored((summary.xp() > 0 ? "  +" : "+") + coins, 0xFFAA00));
        }
        player.displayClientMessage(line, true);
    }

    private void syncBar(ServerPlayer player) {
        UUID id = player.getUUID();
        PresentationConfig config = rules.get().config().presentation();
        Optional<DailyAssignment> shown = challenges.shown(id);
        if (shown.isEmpty() || !config.challengeBossBar() || !wants(player, NoticePreferences.CHALLENGE_BAR)) {
            removeBar(id);
            return;
        }
        DailyAssignment assignment = shown.get();
        ServerBossEvent bar = bars.computeIfAbsent(id, ignored -> new ServerBossEvent(Component.empty(),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS));
        Component title = Component.literal(ChallengeBoard.title(assignment, ProgressGate.pausedNotice(player)));
        if (!title.equals(bar.getName())) {
            bar.setName(title);
        }
        bar.setProgress((float) assignment.progress() / assignment.required());
        bar.setColor(assignment.completed() ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.BLUE);
        bar.addPlayer(player);
    }

    // Game mode changes and notice switches fire no daily update, so every tracked challenge is re-checked here.
    private void refreshBars() {
        server.getPlayerList().getPlayers().forEach(this::syncBar);
    }

    private void removeBar(UUID player) {
        ServerBossEvent bar = bars.remove(player);
        if (bar != null) {
            bar.removeAllPlayers();
        }
    }

    private static String profileName(ServerPlayer player) {
        //? if >=1.21.9 {
        /*return player.getGameProfile().name();*/
        //?} else {
        return player.getGameProfile().getName();
        //?}
    }

    private static boolean showDeathMessages(ServerPlayer player) {
        //? if >=1.21.11 {
        /*return serverLevel(player).getGameRules().get(GameRules.SHOW_DEATH_MESSAGES);*/
        //?} else {
        return serverLevel(player).getGameRules().getBoolean(GameRules.RULE_SHOWDEATHMESSAGES);
        //?}
    }

    private static ServerLevel serverLevel(ServerPlayer player) {
        //? if >=1.21.6 {
        /*return player.level();*/
        //?} else {
        return player.serverLevel();
        //?}
    }

    private Session session(UUID player) {
        return sessions.computeIfAbsent(player, ignored -> new Session());
    }

    private boolean wants(ServerPlayer player, String kind) {
        return notices.wants(player, loadout(player.getUUID()), kind);
    }

    private Loadout loadout(UUID player) {
        Session session = sessions.get(player);
        return session == null ? Loadout.EMPTY : session.loadout;
    }
}
