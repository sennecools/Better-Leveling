package com.betterleveling.integration.cobblemon;

import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.event.GameplayEventSink;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Cobblemon event source, reached only by reflection (CONTRACTS.md section 14). */
public final class CobblemonIntegration implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    private static final String EVENTS = "com.cobblemon.mod.common.api.events.CobblemonEvents";
    private static final String PRIORITY = "com.cobblemon.mod.common.api.Priority";
    private static final String OBSERVABLE = "com.cobblemon.mod.common.api.reactive.Observable";
    private static final String SUBSCRIPTION = "com.cobblemon.mod.common.api.reactive.ObservableSubscription";

    private final Executor serverThread;
    private final GameplayEventSink sink;
    private final List<Object> subscriptions = new ArrayList<>();
    private final Set<String> warnedChannels = ConcurrentHashMap.newKeySet();
    private Method unsubscribe;
    private volatile boolean closed;

    CobblemonIntegration(Executor serverThread, GameplayEventSink sink) {
        this.serverThread = serverThread;
        this.sink = sink;
    }

    public static Optional<CobblemonIntegration> create(MinecraftServer server, GameplayEventSink sink) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(sink, "sink");
        CobblemonIntegration integration = new CobblemonIntegration(serverThread(server), sink);
        CobblemonEventTranslator translator = new CobblemonEventTranslator(
                player -> ((Entity) player).getUUID(), integration::dispatch);
        try {
            integration.subscribeAll(CobblemonIntegration.class.getClassLoader(), translator);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            integration.close();
            LOG.warn("Cobblemon integration disabled: unsupported Cobblemon API ({})", e.toString());
            return Optional.empty();
        }
        return Optional.of(integration);
    }

    /** Runs inline when already on the server thread, otherwise hops with server.execute. */
    static Executor serverThread(MinecraftServer server) {
        return task -> {
            if (server.isSameThread()) {
                task.run();
            } else {
                server.execute(task);
            }
        };
    }

    private void subscribeAll(ClassLoader loader, CobblemonEventTranslator translator) throws ReflectiveOperationException {
        for (Map.Entry<String, List<String>> type : CobblemonEventTranslator.REQUIRED_GETTERS.entrySet()) {
            Reflect.requireGetters(loader, type.getKey(), type.getValue());
        }
        Class<?> events = Class.forName(EVENTS, true, loader);
        Class<?> priority = Class.forName(PRIORITY, true, loader);
        Object lowest = enumConstant(priority, "LOWEST");
        Method subscribe = Class.forName(OBSERVABLE, true, loader).getMethod("subscribe", priority, Consumer.class);
        unsubscribe = Class.forName(SUBSCRIPTION, true, loader).getMethod("unsubscribe");
        Map<String, Consumer<Object>> channels = new LinkedHashMap<>();
        channels.put("POKEMON_CAPTURED", translator::captured);
        channels.put("BATTLE_VICTORY", translator::battleVictory);
        channels.put("EVOLUTION_COMPLETE", translator::evolutionComplete);
        channels.put("HATCH_EGG_POST", translator::eggHatched);
        channels.put("POKEDEX_DATA_CHANGED_PRE", translator::pokedexPre);
        channels.put("POKEDEX_DATA_CHANGED_POST", translator::pokedexPost);
        for (Map.Entry<String, Consumer<Object>> channel : channels.entrySet()) {
            Object observable = events.getField(channel.getKey()).get(null);
            Object subscription = subscribe.invoke(observable, lowest, guarded(channel.getKey(), channel.getValue()));
            subscriptions.add(Objects.requireNonNull(subscription, channel.getKey()));
        }
    }

    Consumer<Object> guarded(String channel, Consumer<Object> handler) {
        return event -> {
            if (closed) {
                return;
            }
            try {
                handler.accept(event);
            } catch (RuntimeException | LinkageError e) {
                if (warnedChannels.add(channel)) {
                    LOG.warn("Cobblemon {} event could not be read; further failures are logged at debug", channel, e);
                } else {
                    LOG.debug("Cobblemon {} event could not be read", channel, e);
                }
            }
        };
    }

    void dispatch(GameplayEvent event) {
        serverThread.execute(() -> {
            if (!closed) {
                sink.accept(event);
            }
        });
    }

    private static Object enumConstant(Class<?> type, String name) throws NoSuchFieldException {
        for (Object constant : type.getEnumConstants()) {
            if (((Enum<?>) constant).name().equals(name)) {
                return constant;
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    @Override
    public void close() {
        closed = true;
        for (Object subscription : subscriptions) {
            try {
                unsubscribe.invoke(subscription);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.debug("Cobblemon unsubscribe failed", e);
            }
        }
        subscriptions.clear();
    }
}
