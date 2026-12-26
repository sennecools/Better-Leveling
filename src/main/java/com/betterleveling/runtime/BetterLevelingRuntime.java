package com.betterleveling.runtime;

import com.betterleveling.api.internal.ApiInstaller;
import com.betterleveling.bridge.RegistryTargets;
import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.config.ConfigException;
import com.betterleveling.config.ConfigService;
import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.feedback.ChallengeTracker;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.LevelingService;
import com.betterleveling.core.service.ReloadOutcome;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.service.ServicePorts;
import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.daily.ConfiguredDailyPlanner;
import com.betterleveling.presentation.Presentation;
import com.betterleveling.progression.ConfiguredProgressionRules;
import com.betterleveling.service.GameplayService;
import com.betterleveling.storage.SqliteStorage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//? if neoforge {
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
//?} else {
/*import net.fabricmc.loader.api.FabricLoader;
*///?}

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

/** One running server's wiring and lifecycle; CONTRACTS.md section 13. */
public final class BetterLevelingRuntime implements ServerContext {

    private static final Logger LOG = LoggerFactory.getLogger(BetterLevelingRuntime.class);
    static final String CONFIG_FILE = "config/betterleveling/config.json";
    static final String DATABASE_FILE = "data/betterleveling/leveling.sqlite";

    private final MinecraftServer server;
    private final MainThreadExecutor mainThread;
    private final Clock clock = Clock.systemUTC();
    private ConfigService config;
    private BetterLevelingConfig startConfig;
    private SqliteStorage storage;
    private volatile RuleSet rules;
    private ActiveIntegrations integrations;
    private Presentation presentation;
    private volatile GameplayService service;
    private HomesWiring installedHomes;
    private volatile boolean stopped;
    private boolean storageClosed;

    private BetterLevelingRuntime(MinecraftServer server) {
        this.server = server;
        this.mainThread = new MainThreadExecutor(server);
    }

    static BetterLevelingRuntime start(MinecraftServer server) throws Exception {
        Objects.requireNonNull(server, "server");
        BetterLevelingRuntime runtime = new BetterLevelingRuntime(server);
        Deque<Step> undo = new ArrayDeque<>();
        try {
            runtime.boot(undo);
        } catch (Exception | LinkageError e) {
            runtime.stopped = true;
            runtime.mainThread.switchToInline();
            while (!undo.isEmpty()) {
                undo.pop().runQuietly();
            }
            throw e;
        }
        return runtime;
    }

    private void boot(Deque<Step> undo) throws Exception {
        config = ConfigService.load(server.getServerDirectory().resolve(CONFIG_FILE));
        startConfig = config.current();

        Path database = server.getWorldPath(LevelResource.ROOT).resolve(DATABASE_FILE);
        storage = SqliteStorage.open(database, startConfig.storage(), mainThread, clock);
        undo.push(new Step("close storage", () -> storage.shutdown(startConfig.storage().shutdownTimeout())));

        rules = buildRules(startConfig);

        integrations = ActiveIntegrations.wire(server, startConfig.integrations(), this::dispatch,
                new IntegrationGate(modLoaded()));
        undo.push(new Step("close integrations", integrations::close));
        IntegrationStatus status = integrations.status();

        presentation = new Presentation(server, this::rules);
        //? if neoforge {
        NeoForge.EVENT_BUS.register(presentation);
        //?}
        undo.push(new Step("close presentation", this::closePresentation));

        GameplayService created = new GameplayService(storage, mainThread, clock, rules,
                new ServicePorts(integrations.coins(), presentation, integrations.chunkPerks(),
                        integrations.questFrontier(), status));
        created.start();
        service = created;
        undo.push(new Step("stop service", created::stop));

        if (status.ftbEssentialsHomes()) {
            HomesWiring homes = integrations.homes().orElseThrow();
            homes.install(uuid -> created.view(uuid)
                    .map(v -> rules().progression().perkTargets(v.level()).homes())
                    .orElse(0));
            installedHomes = homes;
            undo.push(new Step("clear home hook", homes::clear));
        }

        ApiInstaller.install(created);
        undo.push(new Step("uninstall API", () -> ApiInstaller.uninstall(created)));
        ServerContextHolder.install(this);
        LOG.info("Better Leveling started: {}", status);
    }

    /** ServerStoppingEvent: everything but storage, which closes at ServerStoppedEvent. */
    void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        mainThread.switchToInline();
        GameplayService current = service;
        new Step("clear server context", () -> ServerContextHolder.clear(this)).runQuietly();
        new Step("uninstall API", () -> ApiInstaller.uninstall(current)).runQuietly();
        if (installedHomes != null) {
            new Step("clear home hook", installedHomes::clear).runQuietly();
        }
        new Step("close integrations", integrations::close).runQuietly();
        new Step("stop service", current::stop).runQuietly();
        new Step("close presentation", this::closePresentation).runQuietly();
    }

    private void closePresentation() {
        //? if neoforge {
        NeoForge.EVENT_BUS.unregister(presentation);
        //?}
        presentation.close();
    }

    private static Predicate<String> modLoaded() {
        //? if neoforge {
        return ModList.get()::isLoaded;
        //?} else {
        /*return FabricLoader.getInstance()::isModLoaded;
        *///?}
    }

    /** ServerStoppedEvent. */
    void closeStorage() {
        stop();
        if (storageClosed) {
            return;
        }
        storageClosed = true;
        new Step("close storage", () -> {
            if (!storage.shutdown(startConfig.storage().shutdownTimeout())) {
                LOG.warn("Better Leveling: database shutdown timed out; queued work was abandoned");
            }
        }).runQuietly();
    }

    /** §13.2 step 4 sink: forwards to the service once it exists, drops events before and after. */
    void dispatch(GameplayEvent event) {
        GameplayService current = service;
        if (current == null || stopped) {
            return;
        }
        try {
            current.accept(event);
        } catch (RuntimeException e) {
            LOG.error("Better Leveling: handling {} failed", event.getClass().getSimpleName(), e);
        }
    }

    void tick() {
        GameplayService current = service;
        if (current == null || stopped) {
            return;
        }
        try {
            current.tick(server.getTickCount());
        } catch (RuntimeException e) {
            LOG.error("Better Leveling: service tick failed", e);
        }
    }

    boolean running() {
        return !stopped;
    }

    /** Game-event handlers for player-facing output; on Fabric they are reached through the running runtime. */
    public Presentation presentation() {
        return presentation;
    }

    @Override
    public ReloadOutcome reload() {
        if (stopped) {
            return new ReloadOutcome(false, "Better Leveling is not running");
        }
        BetterLevelingConfig previous = rules.config();
        RuleSet next;
        try {
            next = buildRules(config.reload());
        } catch (ConfigException e) {
            LOG.warn("Better Leveling: reload rejected, keeping the previous configuration: {}", e.getMessage());
            return new ReloadOutcome(false, e.getMessage());
        } catch (IllegalArgumentException e) {
            LOG.warn("Better Leveling: reload rejected, keeping the previous configuration", e);
            return new ReloadOutcome(false, "Invalid configuration: " + e.getMessage());
        }
        rules = next;
        service.reload(next);
        integrations.invalidateQuests();
        String message = "Reloaded " + config.file().getFileName();
        BetterLevelingConfig loaded = next.config();
        if (!loaded.integrations().equals(previous.integrations()) || !loaded.storage().equals(previous.storage())) {
            message += "; integrations and storage changes apply after a restart";
        }
        LOG.info("Better Leveling: {}", message);
        return new ReloadOutcome(true, message);
    }

    /** Main thread, after a datapack reload; only the daily planner is rebuilt, on the newly bound tags. */
    void refreshTargets() {
        if (stopped) {
            return;
        }
        RuleSet current = rules;
        try {
            RuleSet next = new RuleSet(current.config(), current.progression(), current.cosmetics(),
                    planner(current.config()));
            rules = next;
            service.reload(next);
        } catch (RuntimeException e) {
            LOG.error("Better Leveling: refreshing challenge targets after a datapack reload failed", e);
        }
    }

    private static RuleSet buildRules(BetterLevelingConfig cfg) {
        return new RuleSet(cfg, new ConfiguredProgressionRules(cfg), new ConfiguredCosmeticCatalog(cfg.cosmetics()),
                planner(cfg));
    }

    private static DailyPlanner planner(BetterLevelingConfig cfg) {
        return new ConfiguredDailyPlanner(cfg, RegistryTargets.capture(),
                message -> LOG.warn("Better Leveling: {}", message));
    }

    @Override
    public MinecraftServer server() {
        return server;
    }

    @Override
    public Executor mainThread() {
        return mainThread;
    }

    @Override
    public Clock clock() {
        return clock;
    }

    @Override
    public RuleSet rules() {
        return rules;
    }

    @Override
    public LevelingService leveling() {
        return service;
    }

    @Override
    public ChallengeTracker challengeTracker() {
        return presentation;
    }

    @Override
    public CoinGateway coins() {
        return integrations.coins();
    }

    @Override
    public IntegrationStatus integrations() {
        return integrations.status();
    }

    private record Step(String name, Action action) {

        void runQuietly() {
            try {
                action.run();
            } catch (Exception | LinkageError e) {
                LOG.error("Better Leveling: {} failed", name, e);
            }
        }
    }

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }
}
