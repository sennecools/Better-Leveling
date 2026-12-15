package com.betterleveling.runtime;

import com.betterleveling.core.perk.ChunkPerkPort;
import com.betterleveling.integration.perks.FtbChunksPerkPort;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

/** Loaded only after the ftbchunks guard passed (§13.3). */
final class ChunksWiring {

    private ChunksWiring() {
    }

    static Optional<ChunkPerkPort> create(MinecraftServer server) {
        return FtbChunksPerkPort.create(server).map(port -> port);
    }
}
