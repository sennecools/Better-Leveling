package com.betterleveling.integration.quests;

import com.betterleveling.core.daily.QuestFrontierProvider;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.event.GameplayEventSink;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/** FTB Quests event source and frontier provider, reached only by reflection (CONTRACTS.md section 14). */
public final class FtbQuestsIntegration implements QuestFrontierProvider, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    private record CachedGraph(Object file, QuestGraph graph) {
    }

    private final MinecraftServer server;
    private final GameplayEventSink sink;
    private final FtbQuestsReflection ftb;
    private final Consumer<Object> cacheListener = file -> invalidate();
    private Object questListener;
    private volatile CachedGraph cached;
    private volatile boolean closed;

    private FtbQuestsIntegration(MinecraftServer server, GameplayEventSink sink, FtbQuestsReflection ftb) {
        this.server = server;
        this.sink = sink;
        this.ftb = ftb;
    }

    public static Optional<FtbQuestsIntegration> create(MinecraftServer server, GameplayEventSink sink) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(sink, "sink");
        FtbQuestsReflection ftb;
        try {
            ftb = FtbQuestsReflection.resolve(FtbQuestsIntegration.class.getClassLoader());
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("FTB Quests integration disabled: unsupported FTB Quests API ({})", e.toString());
            return Optional.empty();
        }
        FtbQuestsIntegration integration = new FtbQuestsIntegration(server, sink, ftb);
        try {
            integration.register();
        } catch (RuntimeException | LinkageError e) {
            integration.close();
            LOG.warn("FTB Quests integration disabled: listener registration failed ({})", e.toString());
            return Optional.empty();
        }
        return Optional.of(integration);
    }

    /** Drop the cached quest graph; rebuilt lazily once. */
    public void invalidate() {
        cached = null;
    }

    @Override
    public List<QuestRef> frontier(UUID player) {
        Objects.requireNonNull(player, "player");
        if (closed) {
            return List.of();
        }
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        Object file = ftb.serverFile();
        if (online == null || file == null) {
            return List.of();
        }
        try {
            Optional<?> team = ftb.teamData(file, online);
            if (team.isEmpty()) {
                return List.of();
            }
            Object teamData = team.get();
            return graph(file).frontier(quest -> ftb.isFrontier(teamData, quest));
        } catch (RuntimeException e) {
            LOG.warn("FTB Quests frontier lookup failed for {}", player, e);
            return List.of();
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        cached = null;
        if (questListener != null) {
            unregister(() -> ftb.unregisterQuestCompleted(questListener));
            questListener = null;
        }
        unregister(() -> ftb.unregisterClearFileCache(cacheListener));
    }

    private synchronized void register() {
        ftb.registerClearFileCache(cacheListener);
        questListener = ftb.registerQuestCompleted(this::onQuestCompleted);
    }

    private void onQuestCompleted(Object event) {
        if (closed) {
            return;
        }
        try {
            Object quest = ftb.completedQuest(event);
            long questId = ftb.questId(quest);
            String code = ftb.questCode(quest);
            List<UUID> members = ftb.onlineMembers(event).stream().map(ServerPlayer::getUUID).toList();
            if (!members.isEmpty()) {
                onMainThread(() -> emit(questId, code, members));
            }
        } catch (RuntimeException e) {
            LOG.warn("Failed to read an FTB Quests completion event", e);
        }
    }

    private void emit(long questId, String code, List<UUID> members) {
        if (closed) {
            return;
        }
        int tier = tierOf(questId, code);
        for (UUID member : members) {
            sink.accept(new GameplayEvent.QuestCompleted(member, code, tier));
        }
    }

    private int tierOf(long questId, String code) {
        Object file = ftb.serverFile();
        if (file == null) {
            LOG.warn("FTB quest {} completed without a loaded quest file; paying tier 1", code);
            return 1;
        }
        OptionalInt tier = graph(file).tier(questId);
        if (tier.isEmpty()) {
            invalidate();
            tier = graph(file).tier(questId);
        }
        if (tier.isEmpty()) {
            LOG.warn("FTB quest {} is missing from the quest graph; paying tier 1", code);
            return 1;
        }
        return tier.getAsInt();
    }

    private QuestGraph graph(Object file) {
        CachedGraph current = cached;
        if (current != null && current.file() == file) {
            return current.graph();
        }
        QuestGraph built = QuestGraph.build(ftb.nodes(file));
        cached = new CachedGraph(file, built);
        return built;
    }

    private void onMainThread(Runnable task) {
        Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                LOG.warn("Failed to publish an FTB Quests completion", e);
            }
        };
        if (server.isSameThread()) {
            guarded.run();
        } else {
            server.execute(guarded);
        }
    }

    private static void unregister(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Failed to unregister an FTB Quests listener ({})", e.toString());
        }
    }
}
