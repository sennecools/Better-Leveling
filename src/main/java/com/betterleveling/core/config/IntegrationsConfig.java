package com.betterleveling.core.config;

/** Each integration is active only when enabled here AND its mod is loaded AND wiring succeeded. */
public record IntegrationsConfig(boolean ftbQuests, boolean ftbChunks, boolean ftbEssentialsHomes, boolean cobblemon,
                                 boolean simpleEconomy) {

    public static IntegrationsConfig defaults() {
        return new IntegrationsConfig(true, true, true, true, true);
    }
}
