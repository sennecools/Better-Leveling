package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.util.Map;

/** XP per broken block id; unlisted blocks give none. */
public record MiningXp(Map<String, Long> blocks) {

    public MiningXp {
        blocks.forEach((id, xp) -> {
            Checks.resourceId(id, "block id");
            Checks.positive(xp, "block xp");
        });
        blocks = Map.copyOf(blocks);
    }

    public static MiningXp defaults() {
        return new MiningXp(DefaultContent.miningXp());
    }
}
