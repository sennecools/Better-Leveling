package com.betterleveling.runtime;

import com.betterleveling.core.event.GameplayEventSink;
import com.betterleveling.integration.cobblemon.CobblemonIntegration;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

/** Loaded only after the cobblemon guard passed (§13.3). */
final class CobblemonWiring {

    private CobblemonWiring() {
    }

    static Optional<AutoCloseable> create(MinecraftServer server, GameplayEventSink sink) {
        return CobblemonIntegration.create(server, sink).map(c -> c);
    }
}
