package com.betterleveling.core.service;

/** Which optional integrations were successfully wired at server start. */
public record IntegrationStatus(boolean ftbQuests, boolean ftbChunks, boolean ftbEssentialsHomes, boolean cobblemon,
                                boolean simpleEconomy) {

    public static final IntegrationStatus NONE = new IntegrationStatus(false, false, false, false, false);
}
