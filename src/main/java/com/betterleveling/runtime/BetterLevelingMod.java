package com.betterleveling.runtime;

import com.betterleveling.command.BetterLevelingCommands;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point; server lifecycle and gameplay routing live on NeoForge.EVENT_BUS (§13.2). */
@Mod("betterleveling")
public final class BetterLevelingMod {

    private static final Logger LOG = LoggerFactory.getLogger(BetterLevelingMod.class);

    private volatile BetterLevelingRuntime runtime;
    private final GameplayRouter router = new GameplayRouter(this::currentRuntime);

    public BetterLevelingMod(IEventBus modBus, ModContainer container) {
        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener(ServerStartingEvent.class, this::onServerStarting);
        gameBus.addListener(ServerStoppingEvent.class, this::onServerStopping);
        gameBus.addListener(ServerStoppedEvent.class, this::onServerStopped);
        router.register(gameBus);
        BetterLevelingCommands.register(gameBus);
    }

    private BetterLevelingRuntime currentRuntime() {
        BetterLevelingRuntime current = runtime;
        return current != null && current.running() ? current : null;
    }

    private void onServerStarting(ServerStartingEvent event) {
        router.reset();
        try {
            runtime = BetterLevelingRuntime.start(event.getServer());
        } catch (Exception | LinkageError e) {
            runtime = null;
            LOG.error("Better Leveling failed to start and is disabled for this server run", e);
        }
    }

    private void onServerStopping(ServerStoppingEvent event) {
        BetterLevelingRuntime current = runtime;
        if (current != null) {
            current.stop();
        }
        router.reset();
    }

    private void onServerStopped(ServerStoppedEvent event) {
        BetterLevelingRuntime current = runtime;
        runtime = null;
        if (current != null) {
            current.closeStorage();
        }
    }
}
