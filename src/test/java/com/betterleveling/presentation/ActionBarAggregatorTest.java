package com.betterleveling.presentation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActionBarAggregatorTest {

    private final ActionBarAggregator aggregator = new ActionBarAggregator();
    private final UUID player = UUID.randomUUID();

    @Test
    void sumsUntilTheWindowOfTheFirstGainCloses() {
        aggregator.addXp(player, 100, 5);
        aggregator.addXp(player, 139, 7);
        aggregator.addCoins(player, 120, 50, "50 coins");

        assertEquals(List.of(), aggregator.drain(139, 40));
        assertEquals(List.of(new ActionBarAggregator.Summary(player, 12, 50, List.of("50 coins"))),
                aggregator.drain(140, 40));
        assertEquals(List.of(), aggregator.drain(500, 40));
    }

    @Test
    void forgetsDroppedPlayers() {
        aggregator.addXp(player, 0, 5);
        aggregator.drop(player);

        assertEquals(List.of(), aggregator.drain(100, 40));
    }
}
