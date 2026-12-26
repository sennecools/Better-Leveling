package com.betterleveling.runtime;

import com.betterleveling.command.BetterLevelingCommands;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
//?} else {
/*import com.betterleveling.presentation.Presentation;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
*///?}

/** Entry point; server lifecycle and gameplay routing live on the loader's game events (§13.2). */
//? if neoforge {
@Mod("betterleveling")
public final class BetterLevelingMod {
//?} else {
/*public final class BetterLevelingMod implements ModInitializer {
*///?}

    private static final Logger LOG = LoggerFactory.getLogger(BetterLevelingMod.class);

    private volatile BetterLevelingRuntime runtime;
    private final GameplayRouter router = new GameplayRouter(this::currentRuntime);

    //? if neoforge {
    public BetterLevelingMod(IEventBus modBus, ModContainer container) {
        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener(ServerStartingEvent.class, event -> onServerStarting(event.getServer()));
        gameBus.addListener(ServerStoppingEvent.class, event -> onServerStopping());
        gameBus.addListener(ServerStoppedEvent.class, event -> onServerStopped());
        gameBus.addListener(OnDatapackSyncEvent.class, event -> {
            // A null player marks a datapack reload instead of a join
            if (event.getPlayer() == null) {
                onDatapackReloaded();
            }
        });
        router.register(gameBus);
        BetterLevelingCommands.register(gameBus);
    }
    //?} else {
    /*@Override
    public void onInitialize() {
        // SERVER_STARTED, like NeoForge's ServerStartingEvent, runs once the levels are loaded and before the first tick
        ServerLifecycleEvents.SERVER_STARTED.register(this::onServerStarting);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> onServerStopping());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> onServerStopped());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                onDatapackReloaded();
            }
        });
        router.register();
        BetterLevelingCommands.register();
        Presentation.registerFabric(this::currentRuntime);
    }
    *///?}

    private BetterLevelingRuntime currentRuntime() {
        BetterLevelingRuntime current = runtime;
        return current != null && current.running() ? current : null;
    }

    private void onServerStarting(MinecraftServer server) {
        router.reset();
        try {
            runtime = BetterLevelingRuntime.start(server);
        } catch (Exception | LinkageError e) {
            runtime = null;
            LOG.error("Better Leveling failed to start and is disabled for this server run", e);
        }
    }

    private void onDatapackReloaded() {
        BetterLevelingRuntime current = currentRuntime();
        if (current != null) {
            current.refreshTargets();
        }
    }

    private void onServerStopping() {
        BetterLevelingRuntime current = runtime;
        if (current != null) {
            current.stop();
        }
        router.reset();
    }

    private void onServerStopped() {
        BetterLevelingRuntime current = runtime;
        runtime = null;
        if (current != null) {
            current.closeStorage();
        }
    }
}
