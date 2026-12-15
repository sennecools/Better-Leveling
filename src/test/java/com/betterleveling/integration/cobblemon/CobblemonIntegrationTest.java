package com.betterleveling.integration.cobblemon;

import com.betterleveling.core.event.GameplayEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CobblemonIntegrationTest {

    private static final GameplayEvent EVENT = new GameplayEvent.PlayerLeft(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final List<Runnable> queued = new ArrayList<>();
    private final List<GameplayEvent> delivered = new ArrayList<>();
    private final CobblemonIntegration integration = new CobblemonIntegration(queued::add, delivered::add);

    @Test
    void dispatchRunsThroughServerThreadExecutor() {
        integration.dispatch(EVENT);
        assertTrue(delivered.isEmpty());

        queued.forEach(Runnable::run);

        assertEquals(List.of(EVENT), delivered);
    }

    @Test
    void eventsQueuedBeforeCloseAreDropped() {
        integration.dispatch(EVENT);
        integration.close();

        queued.forEach(Runnable::run);

        assertTrue(delivered.isEmpty());
    }

    @Test
    void guardedHandlerSwallowsFailuresAndStopsAfterClose() {
        List<Object> handled = new ArrayList<>();
        Consumer<Object> guarded = integration.guarded("TEST", event -> {
            handled.add(event);
            throw new IllegalStateException("boom");
        });

        assertDoesNotThrow(() -> guarded.accept("a"));
        assertDoesNotThrow(() -> guarded.accept("b"));
        integration.close();
        guarded.accept("c");

        assertEquals(List.of("a", "b"), handled);
    }
}
