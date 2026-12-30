package com.betterleveling.presentation;

//? if neoforge && <1.21.2 {
import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.daily.ConfiguredDailyPlanner;
import com.betterleveling.progression.ConfiguredProgressionRules;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Publishes feedback for real server players and looks at what each of them gets.
class PresentationNoticesTest {

    private static final String SELECTED_SOUND = "sound entity.firework_rocket.twinkle";
    private static final Loadout MYTHIC =
            Loadout.EMPTY.withEquipped(CosmeticCategory.LEVEL_UP_EFFECT, Optional.of("effect_mythic"));
    private static final Set<UUID> SAW_FIREWORK = new HashSet<>();
    private static final Consumer<EntityJoinLevelEvent> ROCKETS = PresentationNoticesTest::rocketLaunched;

    // Stands in for com.senne.betterui.Notices.
    public static final class Choices {
        private static final Map<String, Boolean> CHOSEN = new HashMap<>();

        public static boolean wants(ServerPlayer player, String kind, boolean fallback) {
            return CHOSEN.getOrDefault(player.getUUID() + " " + kind, fallback);
        }

        public static void set(ServerPlayer player, String kind, boolean on) {
            CHOSEN.put(player.getUUID() + " " + kind, on);
        }
    }

    // A Better-UI that draws notices itself.
    public static final class Drawing {
        private static final List<String> SHOWN = new ArrayList<>();

        public static boolean wants(ServerPlayer player, String kind, boolean fallback) {
            return Choices.wants(player, kind, fallback);
        }

        public static void set(ServerPlayer player, String kind, boolean on) {
            Choices.set(player, kind, on);
        }

        public static boolean show(ServerPlayer player, String kind, String json) {
            SHOWN.add(kind + " " + json);
            return true;
        }
    }

    private record Client(ServerPlayer player, EmbeddedChannel channel) {
        private UUID id() {
            return player.getUUID();
        }
    }

    @TempDir
    static Path serverDir;
    private static GameTestServer server;
    private static RuleSet rules;

    private Client alex;
    private Client sam;
    private Presentation presentation;
    private ServerContext installed;
    private ServerContext replaced;

    @BeforeAll
    static void startServer() throws Exception {
        BetterLevelingConfig config = BetterLevelingConfig.defaults();
        rules = new RuleSet(config, new ConfiguredProgressionRules(config),
                new ConfiguredCosmeticCatalog(config.cosmetics()), new ConfiguredDailyPlanner(config));
        var access = LevelStorageSource.createDefault(serverDir.resolve("saves")).createAccess("world");
        // The server refuses to start without a test function; this one never runs because the server never ticks.
        TestFunction unused = new TestFunction("batch", "unused", "minecraft:unused", 1, 0L, true, helper -> { });
        server = GameTestServer.create(Thread.currentThread(), access, ServerPacksSource.createPackRepository(access),
                List.of(unused), BlockPos.ZERO);
        server.initServer();
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, ROCKETS);
    }

    @AfterAll
    static void stopServer() {
        NeoForge.EVENT_BUS.unregister(ROCKETS);
        if (server != null) {
            ServerLifecycleHooks.handleServerStopping(server);
            server.stopServer();
            ServerLifecycleHooks.handleServerStopped(server);
        }
        server = null;
    }

    // The entity tracker asks the same question, but only for chunks that were already sent.
    private static void rocketLaunched(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof FireworkRocketEntity rocket) {
            server.getPlayerList().getPlayers().stream()
                    .filter(rocket::broadcastToPlayer)
                    .forEach(viewer -> SAW_FIREWORK.add(viewer.getUUID()));
            event.setCanceled(true);
        }
    }

    @BeforeEach
    void setUp() {
        Choices.CHOSEN.clear();
        Drawing.SHOWN.clear();
        SAW_FIREWORK.clear();
        alex = join("Alex");
        sam = join("Sam");
        use(Choices.class.getName());
    }

    @AfterEach
    void removePlayers() {
        presentation.close();
        if (installed != null) {
            ServerContextHolder.clear(installed);
            ServerContextHolder.install(replaced);
            installed = null;
        }
        server.getPlayerList().remove(alex.player());
        server.getPlayerList().remove(sam.player());
    }

    private static Client join(String name) {
        CommonListenerCookie cookie =
                CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player =
                new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return new Client(player, channel);
    }

    private void use(String noticesClass) {
        presentation = new Presentation(server, () -> rules, new NoticePreferences(noticesClass));
        state(alex, MYTHIC);
        state(sam, Loadout.EMPTY);
        received(alex);
        received(sam);
    }

    private void withoutBetterUi() {
        presentation.close();
        use("com.senne.betterui.Missing");
    }

    private void state(Client client, Loadout loadout) {
        PlayerProgressionView view = new PlayerProgressionView(client.id(), 5, 0, 100, 0, "*", Optional.empty(),
                Optional.empty(), List.of(), "[5]");
        presentation.publish(new Feedback.PlayerStateChanged(client.id(), view, loadout));
    }

    private List<String> levelUp(Client client, Loadout loadout) {
        SAW_FIREWORK.clear();
        presentation.publish(new Feedback.LevelUp(client.id(), 4, 5, List.of()));
        state(client, loadout);
        return received(client);
    }

    private final List<String> popup = List.of("subtitle LEVEL UP", "title L", "Alex reached Level 5");
    private final List<String> popupAndSound =
            Stream.concat(popup.stream(), Stream.of(SELECTED_SOUND)).toList();

    private List<String> gain(Client client) {
        presentation.showGains(new ActionBarAggregator.Summary(client.id(), 25, 0, List.of()));
        return received(client);
    }

    private List<String> gainCoins(Client client, OptionalInt milestone) throws ReflectiveOperationException {
        presentation.publish(new Feedback.XpGained(client.id(), XpSource.MINING, 25));
        presentation.publish(new Feedback.CoinsGained(client.id(), 10_000, "100 coins", milestone));
        // The test server never ticks, so the gain window is closed by moving its clock.
        Field ticks = MinecraftServer.class.getDeclaredField("tickCount");
        ticks.setAccessible(true);
        ticks.setInt(server, server.getTickCount() + rules.config().presentation().actionBarAggregateTicks());
        return refresh(client);
    }

    private void reachMilestone(Client client) {
        presentation.publish(new Feedback.LevelUp(client.id(), 9, 10, List.of(milestone(10, 10_000, 0, 0, 0))));
        state(client, Loadout.EMPTY);
        received(client);
    }

    @Test
    void coinsOnAShownRewardCardAreLeftOutOfTheActionBarOnce() throws ReflectiveOperationException {
        use(Drawing.class.getName());
        install(ALL_INTEGRATIONS);
        reachMilestone(alex);

        assertEquals(List.of("+25 XP  +100 coins"), gainCoins(alex, OptionalInt.empty()));
        assertEquals(List.of("+25 XP  +100 coins"), gainCoins(alex, OptionalInt.of(20)));
        assertEquals(List.of("+25 XP"), gainCoins(alex, OptionalInt.of(10)));
        assertEquals(List.of("+25 XP  +100 coins"), gainCoins(alex, OptionalInt.of(10)));
    }

    @Test
    void withoutARewardCardMilestoneCoinsStayInTheActionBar() throws ReflectiveOperationException {
        install(ALL_INTEGRATIONS);
        reachMilestone(alex);
        assertEquals(List.of("+25 XP  +100 coins"), gainCoins(alex, OptionalInt.of(10)));

        presentation.close();
        use(Drawing.class.getName());
        Choices.set(alex.player(), NoticePreferences.POPUP, false);
        reachMilestone(alex);
        assertEquals(List.of("+25 XP  +100 coins"), gainCoins(alex, OptionalInt.of(10)));
    }

    private List<String> unlock(Client client, CosmeticSource source) {
        presentation.publish(new Feedback.CosmeticUnlocked(client.id(), "join_herald", source));
        return received(client);
    }

    private static DailyAssignment challenge(int progress) {
        return new DailyAssignment(0, "mine_any", ChallengeType.MINE_BLOCK, "*", "Mine blocks", 10, progress, false,
                1, 0, false);
    }

    private List<String> completeChallenge(Client client) {
        presentation.publish(new Feedback.ChallengeCompleted(client.id(), challenge(10)));
        return received(client);
    }

    private List<String> trackChallenge(Client client) {
        presentation.publish(new Feedback.DailyUpdated(client.id(),
                new DailyDay(client.id(), LocalDate.of(2026, 12, 15), 0, false, List.of(challenge(3)))));
        presentation.track(client.id(), 0);
        return received(client);
    }

    private List<String> refresh(Client client) {
        presentation.serverTick();
        return received(client);
    }

    private static List<String> received(Client client) {
        List<String> notices = new ArrayList<>();
        for (Object message = client.channel().readOutbound(); message != null;
                message = client.channel().readOutbound()) {
            switch (message) {
                case ClientboundSystemChatPacket line -> notices.add(line.content().getString());
                case ClientboundSetTitleTextPacket title -> notices.add("title " + title.text().getString());
                case ClientboundSetSubtitleTextPacket line -> notices.add("subtitle " + line.text().getString());
                case ClientboundSoundPacket sound ->
                        notices.add("sound " + sound.getSound().value().getLocation().getPath());
                case ClientboundBossEventPacket bar -> bar.dispatch(new ClientboundBossEventPacket.Handler() {
                    @Override
                    public void add(UUID id, Component name, float progress, BossEvent.BossBarColor color,
                                    BossEvent.BossBarOverlay overlay, boolean darken, boolean music, boolean fog) {
                        notices.add("bar on");
                    }

                    @Override
                    public void remove(UUID id) {
                        notices.add("bar off");
                    }
                });
                default -> {
                }
            }
        }
        return notices;
    }

    @Test
    void withoutAChoiceEverythingArrives() {
        assertEquals(popupAndSound, levelUp(alex, MYTHIC));
        assertEquals(Set.of(alex.id(), sam.id()), SAW_FIREWORK);
        assertEquals(List.of("+25 XP"), gain(alex));
        assertEquals(List.of("Cosmetic unlocked: Herald"), unlock(alex, CosmeticSource.MILESTONE));
        assertEquals(List.of("Daily challenge complete: Mine blocks (+1 XP)"), completeChallenge(alex));
        assertEquals(List.of("bar on"), trackChallenge(alex));
    }

    @Test
    void withoutThePopupTheSelectedEffectStays() {
        Choices.set(alex.player(), NoticePreferences.POPUP, false);

        assertEquals(List.of(SELECTED_SOUND), levelUp(alex, MYTHIC));
        assertEquals(Set.of(alex.id(), sam.id()), SAW_FIREWORK);
    }

    @Test
    void effectsAreHiddenOnlyFromWhoeverSwitchedThemOff() {
        Choices.set(alex.player(), NoticePreferences.EFFECTS, false);
        assertEquals(popup, levelUp(alex, MYTHIC));
        assertEquals(Set.of(sam.id()), SAW_FIREWORK);

        Choices.set(alex.player(), NoticePreferences.EFFECTS, true);
        Choices.set(sam.player(), NoticePreferences.EFFECTS, false);
        assertEquals(popupAndSound, levelUp(alex, MYTHIC));
        assertEquals(Set.of(alex.id()), SAW_FIREWORK);
    }

    @Test
    void aSwitchSavedBeforeBetterUiHidesTheLevelUpUntilThePlayerChooses() {
        Loadout off = MYTHIC.withToggle(CosmeticToggle.LEVEL_UP_EFFECTS, false);
        assertEquals(List.of(), levelUp(alex, off));
        assertEquals(Set.of(), SAW_FIREWORK);

        Choices.set(alex.player(), NoticePreferences.EFFECTS, true);
        assertEquals(List.of(SELECTED_SOUND), levelUp(alex, off));
        assertEquals(Set.of(alex.id(), sam.id()), SAW_FIREWORK);
    }

    @Test
    void withoutBetterUiTheSavedSwitchesWorkAsBefore() {
        withoutBetterUi();
        state(sam, Loadout.EMPTY.withToggle(CosmeticToggle.LEVEL_UP_EFFECTS, false));
        assertEquals(popupAndSound, levelUp(alex, MYTHIC));
        assertEquals(Set.of(alex.id(), sam.id()), SAW_FIREWORK);

        Loadout off = MYTHIC.withToggle(CosmeticToggle.LEVEL_UP_EFFECTS, false)
                .withToggle(CosmeticToggle.XP_ACTIONBAR, false)
                .withToggle(CosmeticToggle.CHALLENGE_BOSSBAR, false);
        assertEquals(List.of(), levelUp(alex, off));
        assertEquals(Set.of(), SAW_FIREWORK);
        assertEquals(List.of(), gain(alex));
        assertEquals(List.of(), trackChallenge(alex));
    }

    @Test
    void gainsAndCompletedChallengesFollowTheirSwitches() {
        Choices.set(alex.player(), NoticePreferences.GAINS, false);
        assertEquals(List.of(), gain(alex));
        assertEquals(List.of("+25 XP"), gain(sam));

        Choices.set(alex.player(), NoticePreferences.CHALLENGE_DONE, false);
        assertEquals(List.of(), completeChallenge(alex));
    }

    @Test
    void onlyMilestoneUnlocksCanBeSwitchedOff() {
        Choices.set(alex.player(), NoticePreferences.UNLOCKS, false);

        assertEquals(List.of(), unlock(alex, CosmeticSource.MILESTONE));
        assertEquals(List.of("Cosmetic unlocked: Herald"), unlock(alex, CosmeticSource.PURCHASE));
        assertEquals(List.of("Cosmetic unlocked: Herald"), unlock(alex, CosmeticSource.ADMIN));
    }

    @Test
    void playerMessagesAreHiddenOnlyFromWhoeverSwitchedThemOff() {
        Choices.set(alex.player(), NoticePreferences.PLAYER_MESSAGES, false);
        presentation.playerLoggedIn(sam.player());
        state(sam, Loadout.EMPTY.withEquipped(CosmeticCategory.JOIN_MESSAGE, Optional.of("join_herald")));

        assertEquals(List.of(), received(alex));
        assertEquals(List.of("Sam has arrived!"), received(sam));
    }

    @Test
    void theBarOfATrackedChallengeFollowsItsSwitch() {
        Choices.set(alex.player(), NoticePreferences.CHALLENGE_BAR, false);
        assertEquals(List.of(), trackChallenge(alex));
        assertEquals(List.of(), refresh(alex));
        assertEquals(OptionalInt.of(0), presentation.tracked(alex.id()));

        Choices.set(alex.player(), NoticePreferences.CHALLENGE_BAR, true);
        assertEquals(List.of("bar on"), refresh(alex));
        assertEquals(List.of(), refresh(alex));

        Choices.set(alex.player(), NoticePreferences.CHALLENGE_BAR, false);
        assertEquals(List.of("bar off"), refresh(alex));
    }

    @Test
    void theVanillaTitleTypesTheLevelAndNamesTheUnlock() {
        presentation.publish(new Feedback.LevelUp(alex.id(), 4, 5, List.of()));
        unlock(alex, CosmeticSource.MILESTONE);
        state(alex, MYTHIC);

        List<String> seen = new ArrayList<>(received(alex));
        for (int tick = 0; tick < 20; tick++) {
            seen.addAll(refresh(alex));
        }
        seen.removeIf(entry -> !entry.startsWith("title") && !entry.startsWith("subtitle"));

        assertEquals(List.of("subtitle Join message unlocked: Herald", "title L", "title Le", "title Lev",
                "title Leve", "title Level", "title Level ", "title Level 5"), seen);
    }

    @Test
    void betterUiGetsOneNoticeForSeveralLevelUpsAndNoTitle() {
        use(Drawing.class.getName());
        presentation.publish(new Feedback.LevelUp(alex.id(), 4, 5, List.of()));
        presentation.publish(new Feedback.LevelUp(alex.id(), 5, 7, List.of()));
        unlock(alex, CosmeticSource.MILESTONE);
        state(alex, Loadout.EMPTY);

        assertEquals(List.of("Alex reached Level 7", "sound entity.player.levelup"), received(alex));
        assertEquals(List.of(), received(sam));
        assertEquals(1, Drawing.SHOWN.size());
        assertTrue(Drawing.SHOWN.get(0).startsWith(
                "level.popup {\"level\":7,\"oldLevel\":4,\"unlocks\":[{\"label\":\"Join message\",\"name\":\"Herald\""));

        Drawing.SHOWN.clear();
        presentation.publish(new Feedback.LevelUp(alex.id(), 7, 9, List.of()));
        state(alex, Loadout.EMPTY);
        assertEquals(List.of("level.popup {\"level\":9,\"oldLevel\":7,\"unlocks\":[]}"), Drawing.SHOWN);
    }

    @Test
    void theNoticeNamesTheNewCategories() {
        String json = LevelAnnouncement.json(39, 40, List.of(
                new CosmeticDefinition("chat", CosmeticCategory.CHAT_COLOR, "Sky Text", 0, 20, "", List.of(1), ""),
                new CosmeticDefinition("plate", CosmeticCategory.NAME_PLATE, "Plate", 0, 40, "", List.of(1, 2), "")),
                List.of(), Optional.empty());

        assertTrue(json.contains("\"label\":\"Chat color\""), json);
        assertTrue(json.contains("\"label\":\"Name plate\""), json);
    }

    @Test
    void theSwitchesDecideWhatBetterUiGets() {
        use(Drawing.class.getName());
        Choices.set(alex.player(), NoticePreferences.UNLOCKS, false);
        presentation.publish(new Feedback.LevelUp(alex.id(), 4, 5, List.of()));
        unlock(alex, CosmeticSource.MILESTONE);
        state(alex, Loadout.EMPTY);
        assertEquals(List.of("level.popup {\"level\":5,\"oldLevel\":4,\"unlocks\":[]}"), Drawing.SHOWN);
        received(alex);

        Drawing.SHOWN.clear();
        Choices.set(alex.player(), NoticePreferences.POPUP, false);
        assertEquals(List.of("sound entity.player.levelup"), levelUp(alex, Loadout.EMPTY));
        assertEquals(List.of(), Drawing.SHOWN);
    }

    private static final IntegrationStatus ALL_INTEGRATIONS = new IntegrationStatus(true, true, true, true, true);

    private static LevelMilestone milestone(int level, long coins, int claims, int forceLoads, int homes) {
        return new LevelMilestone(level, coins, List.of(), claims, forceLoads, homes);
    }

    private static ServerContext context(IntegrationStatus integrations, String smallestCoin) {
        CoinGateway coins = (CoinGateway) Proxy.newProxyInstance(CoinGateway.class.getClassLoader(),
                new Class<?>[] {CoinGateway.class}, (proxy, method, args) -> {
                    assertEquals("format", method.getName());
                    return smallestCoin;
                });
        return (ServerContext) Proxy.newProxyInstance(ServerContext.class.getClassLoader(),
                new Class<?>[] {ServerContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "integrations" -> integrations;
                    case "coins" -> coins;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    // The test server runs the mod's own runtime, so its context is put back afterwards.
    private void install(IntegrationStatus integrations) {
        replaced = ServerContextHolder.require();
        ServerContextHolder.clear(replaced);
        installed = context(integrations, "0.01 coins");
        ServerContextHolder.install(installed);
    }

    private static JsonObject shownNotice() {
        assertEquals(1, Drawing.SHOWN.size());
        return JsonParser.parseString(Drawing.SHOWN.get(0).substring("level.popup ".length())).getAsJsonObject();
    }

    @Test
    void severalMilestonesSendSummedRewardsAndTheEffectColors() {
        use(Drawing.class.getName());
        install(ALL_INTEGRATIONS);
        presentation.publish(new Feedback.LevelUp(alex.id(), 9, 10, List.of(milestone(10, 10_000, 2, 0, 0))));
        presentation.publish(new Feedback.LevelUp(alex.id(), 10, 25,
                List.of(milestone(20, 20_000, 2, 1, 0), milestone(25, 25_000, 0, 0, 1))));
        unlock(alex, CosmeticSource.MILESTONE);
        state(alex, MYTHIC);

        JsonObject notice = shownNotice();
        assertEquals(JsonParser.parseString("{'coins':55000,'coinDecimals':2,'claimChunks':4,'forceLoadChunks':1,"
                + "'homes':1,'major':true,'fireworks':true,'unlockCount':1}"), notice.get("rewards"));
        assertEquals(rules.cosmetics().find("effect_mythic").orElseThrow().colors(),
                notice.getAsJsonArray("effectColors").asList().stream().map(color -> color.getAsInt()).toList());
        assertEquals(9, notice.get("oldLevel").getAsInt());

        Drawing.SHOWN.clear();
        presentation.publish(new Feedback.LevelUp(alex.id(), 25, 26, List.of()));
        state(alex, Loadout.EMPTY);
        assertEquals("level.popup {\"level\":26,\"oldLevel\":25,\"unlocks\":[]}", Drawing.SHOWN.get(0));
    }

    @Test
    void missingIntegrationsAndSwitchedOffEffectsAreLeftOutOfTheRewards() {
        use(Drawing.class.getName());
        install(IntegrationStatus.NONE);
        Choices.set(alex.player(), NoticePreferences.EFFECTS, false);
        Choices.set(alex.player(), NoticePreferences.UNLOCKS, false);
        presentation.publish(new Feedback.LevelUp(alex.id(), 9, 10, List.of(milestone(10, 10_000, 2, 1, 1))));
        unlock(alex, CosmeticSource.MILESTONE);
        state(alex, Loadout.EMPTY);

        assertEquals(JsonParser.parseString("{'coins':0,'coinDecimals':0,'claimChunks':0,'forceLoadChunks':0,"
                + "'homes':0,'major':false,'fireworks':false,'unlockCount':0}"), shownNotice().get("rewards"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1 coin    | 5000 | 0", "$1 | 5000 | 0", "0.01 coins | 5000 | 2", "$0.01 | 5000 | 2",
            "0.000001 ¤ | 5000 | 6", "1 | 0 | 0"})
    void theCoinUnitFollowsTheCurrency(String smallestCoin, long coins, int decimals) {
        LevelAnnouncement.Rewards rewards = LevelAnnouncement.Rewards.of(List.of(milestone(5, 5000, 0, 0, 0)),
                Optional.of(context(ALL_INTEGRATIONS, smallestCoin)), true);

        assertEquals(coins, rewards.coins());
        assertEquals(decimals, rewards.coinDecimals());
    }

    @Test
    void theUnlockCountIncludesWhatTheCapLeavesOut() {
        List<CosmeticDefinition> unlocks = java.util.stream.IntStream.range(0, 10)
                .mapToObj(i -> new CosmeticDefinition("chat" + i, CosmeticCategory.CHAT_COLOR, "Sky " + i, 0, 20, "",
                        List.of(1), ""))
                .toList();
        JsonObject notice = JsonParser.parseString(LevelAnnouncement.json(4, 5, unlocks, List.of(),
                Optional.of(LevelAnnouncement.Rewards.of(List.of(milestone(5, 0, 0, 0, 0)), Optional.empty(), true))))
                .getAsJsonObject();

        assertEquals(8, notice.getAsJsonArray("unlocks").size());
        assertEquals(10, notice.getAsJsonObject("rewards").get("unlockCount").getAsInt());
    }
}
//?}
