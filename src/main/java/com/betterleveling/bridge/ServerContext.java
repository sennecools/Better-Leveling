package com.betterleveling.bridge;

import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.feedback.ChallengeTracker;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.LevelingService;
import com.betterleveling.core.service.ReloadOutcome;
import com.betterleveling.core.service.RuleSet;
import net.minecraft.server.MinecraftServer;

import java.time.Clock;
import java.util.concurrent.Executor;

/** One running server's wiring. Implemented by runtime.BetterLevelingRuntime; CONTRACTS.md section 13. */
public interface ServerContext {

    MinecraftServer server();

    /** server.execute while running; inline on the calling thread once stopping. */
    Executor mainThread();

    Clock clock();

    /** Current rules; replaced atomically by reload. */
    RuleSet rules();

    LevelingService leveling();

    ChallengeTracker challengeTracker();

    CoinGateway coins();

    IntegrationStatus integrations();

    /** Main thread only. Keeps the previous rules on failure. */
    ReloadOutcome reload();
}
