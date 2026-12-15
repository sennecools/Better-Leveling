package com.betterleveling.core.service;

import com.betterleveling.core.daily.QuestFrontierProvider;
import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.feedback.FeedbackSink;
import com.betterleveling.core.perk.ChunkPerkPort;

import java.util.Objects;

/** Fixed for one server run; absent integrations use the no-op factories of each port. */
public record ServicePorts(CoinGateway coins, FeedbackSink feedback, ChunkPerkPort chunkPerks,
                          QuestFrontierProvider questFrontier, IntegrationStatus integrations) {

    public ServicePorts {
        Objects.requireNonNull(coins, "coins");
        Objects.requireNonNull(feedback, "feedback");
        Objects.requireNonNull(chunkPerks, "chunkPerks");
        Objects.requireNonNull(questFrontier, "questFrontier");
        Objects.requireNonNull(integrations, "integrations");
    }
}
