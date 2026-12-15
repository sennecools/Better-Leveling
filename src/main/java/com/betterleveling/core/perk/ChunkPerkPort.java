package com.betterleveling.core.perk;

import java.util.Optional;
import java.util.UUID;

/** Main thread only. Implemented by integration.perks.FtbChunksPerkPort; CONTRACTS.md section 10. */
public interface ChunkPerkPort {

    /** Current absolute values; empty when FTB Chunks has no data for the player or is unavailable. */
    Optional<ChunkExtras> read(UUID player);

    /** Sets absolute values, markDirty, updateLimits and SendGeneralDataPacket; false when not applied. */
    boolean write(UUID player, ChunkExtras extras);

    static ChunkPerkPort unavailable() {
        return new ChunkPerkPort() {
            @Override
            public Optional<ChunkExtras> read(UUID player) {
                return Optional.empty();
            }

            @Override
            public boolean write(UUID player, ChunkExtras extras) {
                return false;
            }
        };
    }
}
