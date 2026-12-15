package com.betterleveling.runtime;

import com.betterleveling.core.event.GameplayEventSink;
import com.betterleveling.integration.quests.FtbQuestsIntegration;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

/** Loaded only after the ftbquests guard passed (§13.3). */
final class QuestsWiring {

    private QuestsWiring() {
    }

    static Optional<QuestHook> create(MinecraftServer server, GameplayEventSink sink) {
        return FtbQuestsIntegration.create(server, sink).map(q -> new QuestHook(q, q::invalidate, q));
    }
}
