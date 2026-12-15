package com.betterleveling.core.perk;

import com.betterleveling.core.Checks;

/** Absolute FTB Chunks personal extraClaimChunks / extraForceLoadChunks values. */
public record ChunkExtras(int claimChunks, int forceLoadChunks) {

    public static final ChunkExtras ZERO = new ChunkExtras(0, 0);

    public ChunkExtras {
        Checks.nonNegative(claimChunks, "claimChunks");
        Checks.nonNegative(forceLoadChunks, "forceLoadChunks");
    }
}
