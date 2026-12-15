package com.betterleveling.core.perk;

import com.betterleveling.core.Checks;

/** Cumulative level bonuses from milestones. */
public record PerkTargets(int claimChunks, int forceLoadChunks, int homes) {

    public static final PerkTargets NONE = new PerkTargets(0, 0, 0);

    public PerkTargets {
        Checks.nonNegative(claimChunks, "claimChunks");
        Checks.nonNegative(forceLoadChunks, "forceLoadChunks");
        Checks.nonNegative(homes, "homes");
    }

    public PerkTargets plus(int claims, int forceLoads, int addHomes) {
        return new PerkTargets(Math.addExact(claimChunks, claims), Math.addExact(forceLoadChunks, forceLoads),
                Math.addExact(homes, addHomes));
    }
}
