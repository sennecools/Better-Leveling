package com.betterleveling.runtime;

import com.betterleveling.core.config.IntegrationsConfig;
import com.betterleveling.core.daily.QuestFrontierProvider;
import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.core.event.GameplayEventSink;
import com.betterleveling.core.perk.ChunkPerkPort;
import com.betterleveling.core.service.IntegrationStatus;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/** Result of the §13.3 guards for one server run; absent integrations hold the core no-op ports. */
final class ActiveIntegrations {

    private static final Logger LOG = LoggerFactory.getLogger(ActiveIntegrations.class);

    private final CoinGateway coins;
    private final Optional<QuestHook> quests;
    private final ChunkPerkPort chunkPerks;
    private final Optional<HomesWiring> homes;
    private final Optional<AutoCloseable> cobblemon;
    private final IntegrationStatus status;

    private ActiveIntegrations(Optional<CoinGateway> coins, Optional<QuestHook> quests,
                               Optional<ChunkPerkPort> chunkPerks, Optional<HomesWiring> homes,
                               Optional<AutoCloseable> cobblemon) {
        this.coins = coins.orElseGet(CoinGateway::unavailable);
        this.quests = quests;
        this.chunkPerks = chunkPerks.orElseGet(ChunkPerkPort::unavailable);
        this.homes = homes;
        this.cobblemon = cobblemon;
        this.status = new IntegrationStatus(quests.isPresent(), chunkPerks.isPresent(), homes.isPresent(),
                cobblemon.isPresent(), coins.isPresent());
    }

    static ActiveIntegrations wire(MinecraftServer server, IntegrationsConfig config, GameplayEventSink sink,
                                   IntegrationGate gate) {
        Optional<CoinGateway> coins = gate.wire("SimpleEconomy", config.simpleEconomy(), "simpleeconomy",
                EconomyWiring::create);
        Optional<QuestHook> quests = gate.wire("FTB Quests", config.ftbQuests(), "ftbquests",
                () -> QuestsWiring.create(server, sink));
        Optional<ChunkPerkPort> chunks = gate.wire("FTB Chunks", config.ftbChunks(), "ftbchunks",
                () -> ChunksWiring.create(server));
        Optional<HomesWiring> homes = gate.wire("FTB Essentials homes", config.ftbEssentialsHomes(), "ftbessentials",
                HomesWiring::create);
        Optional<AutoCloseable> cobblemon = gate.wire("Cobblemon", config.cobblemon(), "cobblemon",
                () -> CobblemonWiring.create(server, sink));
        return new ActiveIntegrations(coins, quests, chunks, homes, cobblemon);
    }

    CoinGateway coins() {
        return coins;
    }

    QuestFrontierProvider questFrontier() {
        return quests.map(QuestHook::frontier).orElseGet(QuestFrontierProvider::none);
    }

    ChunkPerkPort chunkPerks() {
        return chunkPerks;
    }

    Optional<HomesWiring> homes() {
        return homes;
    }

    IntegrationStatus status() {
        return status;
    }

    void invalidateQuests() {
        quests.ifPresent(q -> q.invalidate().run());
    }

    void close() {
        cobblemon.ifPresent(c -> closeQuietly("Cobblemon", c));
        quests.ifPresent(q -> closeQuietly("FTB Quests", q.closer()));
    }

    private static void closeQuietly(String name, AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception | LinkageError e) {
            LOG.error("Better Leveling: closing the {} integration failed", name, e);
        }
    }
}
