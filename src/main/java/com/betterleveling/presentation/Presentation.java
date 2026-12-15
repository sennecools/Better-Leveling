package com.betterleveling.presentation;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.bridge.TextGradients;
import com.betterleveling.core.config.PresentationConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticToggle;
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
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Supplier;

/** Main thread only; registered on the game bus by the runtime. */
public final class Presentation implements FeedbackSink, ChallengeTracker {

    // A state that arrives later than this belongs to something other than the login.
    private static final long JOIN_ANNOUNCE_WINDOW_TICKS = 200;
    private static final long NOT_JOINING = -1;

    private static final class Session {
        private PlayerProgressionView view;
        private Loadout loadout = Loadout.EMPTY;
        private int pendingLevel;
        private long joinedAt = NOT_JOINING;
    }

    private final MinecraftServer server;
    private final Supplier<RuleSet> rules;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, ServerBossEvent> bars = new HashMap<>();
    private final ActionBarAggregator actionBar = new ActionBarAggregator();
    private final ChallengeBoard challenges = new ChallengeBoard();
    private final TrailEmitter trails;
    private boolean closed;

    public Presentation(MinecraftServer server, Supplier<RuleSet> rules) {
        this.server = Objects.requireNonNull(server, "server");
        this.rules = Objects.requireNonNull(rules, "rules");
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
            case Feedback.CoinsGained gained -> actionBar.addCoins(id, tick, gained.amount(), gained.display());
            case Feedback.LevelUp up -> session(id).pendingLevel = up.newLevel();
            case Feedback.DailyUpdated updated -> {
                challenges.update(updated.day(), tick);
                syncBar(player);
            }
            case Feedback.PlayerStateChanged changed -> stateChanged(player, changed);
            case Feedback.ChallengeCompleted ignored -> {
            }
            case Feedback.CosmeticUnlocked ignored -> {
            }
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

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onNameFormat(PlayerEvent.NameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Session session = sessions.get(player.getUUID());
        if (session == null || session.view == null || !rules.get().config().presentation().nameTags()) {
            return;
        }
        event.setDisplayname(decorate(player, session, event.getDisplayname()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Session session = sessions.get(player.getUUID());
        if (session == null || session.view == null || !rules.get().config().presentation().tabListNames()) {
            return;
        }
        Component existing = event.getDisplayName();
        if (existing != null) {
            event.setDisplayName(decorate(player, session, existing));
        } else {
            Component name = Component.literal(player.getGameProfile().getName());
            event.setDisplayName(PlayerTeam.formatNameForTeam(player.getTeam(), decorate(player, session, name)));
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!closed && event.getEntity() instanceof ServerPlayer player) {
            session(player.getUUID()).joinedAt = server.getTickCount();
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (closed || !(event.getEntity() instanceof ServerPlayer player)) {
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
        removeBar(id);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (closed || !(event.getEntity() instanceof ServerPlayer player)
                || !rules.get().config().presentation().deathMessages()
                || !player.level().getGameRules().getBoolean(GameRules.RULE_SHOWDEATHMESSAGES)) {
            return;
        }
        Team team = player.getTeam();
        if (team == null || team.getDeathMessageVisibility() == Team.Visibility.ALWAYS) {
            announce(player, CosmeticCategory.DEATH_MESSAGE);
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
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
        trails.tick(tick, current);
    }

    private void stateChanged(ServerPlayer player, Feedback.PlayerStateChanged changed) {
        Session session = session(player.getUUID());
        session.view = changed.view();
        session.loadout = changed.loadout();
        trails.set(player.getUUID(), session.loadout);
        player.refreshDisplayName();
        player.refreshTabListName();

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
        }
        syncBar(player);
    }

    private void levelUp(ServerPlayer player, Session session, int level) {
        if (!session.loadout.enabled(CosmeticToggle.LEVEL_UP_EFFECTS)) {
            return;
        }
        RuleSet current = rules.get();
        int starColor = current.progression().starTier(current.progression().star(level)).rgb();
        LevelUpEffects.play(server, player,
                TextGradients.colored(current.progression().formattedStar(level), starColor),
                NameDecor.equipped(session.loadout, current.cosmetics(), CosmeticCategory.LEVEL_UP_EFFECT),
                current.config().presentation());
    }

    private Component decorate(ServerPlayer player, Session session, Component existing) {
        // Another mod may build its name from the already decorated display name.
        if (existing.getString().contains(session.view.formattedStar())) {
            return existing;
        }
        RuleSet current = rules.get();
        int starColor = current.progression().starTier(current.progression().star(session.view.level())).rgb();
        MutableComponent name = Component.empty();
        for (NameDecor.Segment segment
                : NameDecor.prefix(session.view, session.loadout, current.cosmetics(), starColor)) {
            name.append(TextGradients.gradient(segment.text(), segment.colors())).append(" ");
        }
        String profileName = player.getGameProfile().getName();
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
            if (!leaving && Visibility.canSee(viewer, subject)) {
                viewer.sendSystemMessage(line);
            }
        }
    }

    private void showGains(ActionBarAggregator.Summary summary) {
        ServerPlayer player = server.getPlayerList().getPlayer(summary.player());
        if (player == null || !loadout(summary.player()).enabled(CosmeticToggle.XP_ACTIONBAR)) {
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
        if (shown.isEmpty() || !config.challengeBossBar() || !loadout(id).enabled(CosmeticToggle.CHALLENGE_BOSSBAR)) {
            removeBar(id);
            return;
        }
        DailyAssignment assignment = shown.get();
        ServerBossEvent bar = bars.computeIfAbsent(id, ignored -> new ServerBossEvent(Component.empty(),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS));
        bar.setName(Component.literal(assignment.description()
                + " (" + assignment.progress() + "/" + assignment.required() + ")"));
        bar.setProgress((float) assignment.progress() / assignment.required());
        bar.setColor(assignment.completed() ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.BLUE);
        bar.addPlayer(player);
    }

    private void removeBar(UUID player) {
        ServerBossEvent bar = bars.remove(player);
        if (bar != null) {
            bar.removeAllPlayers();
        }
    }

    private Session session(UUID player) {
        return sessions.computeIfAbsent(player, ignored -> new Session());
    }

    private Loadout loadout(UUID player) {
        Session session = sessions.get(player);
        return session == null ? Loadout.EMPTY : session.loadout;
    }
}
