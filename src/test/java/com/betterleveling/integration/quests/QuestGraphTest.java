package com.betterleveling.integration.quests;

import com.betterleveling.core.daily.QuestRef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestGraphTest {

    private static QuestGraph.Node node(long id, Long... deps) {
        return new QuestGraph.Node(id, Long.toHexString(id).toUpperCase(), "Quest " + id, List.of(deps), "h" + id);
    }

    @Test
    void tierBoundariesFollowContract() {
        int[][] expected = {{0, 1}, {1, 1}, {2, 2}, {3, 2}, {4, 3}, {6, 3}, {7, 4}, {10, 4}, {11, 5}, {500, 5}};
        for (int[] pair : expected) {
            assertEquals(pair[1], QuestGraph.tierForDepth(pair[0]), "depth " + pair[0]);
        }
        assertThrows(IllegalArgumentException.class, () -> QuestGraph.tierForDepth(-1));
    }

    @Test
    void depthIsLongestDependencyChain() {
        QuestGraph graph = QuestGraph.build(List.of(node(4, 2L, 3L), node(1), node(2, 1L), node(3, 2L)));
        assertEquals(OptionalInt.of(0), graph.depth(1));
        assertEquals(OptionalInt.of(1), graph.depth(2));
        assertEquals(OptionalInt.of(2), graph.depth(3));
        assertEquals(OptionalInt.of(3), graph.depth(4));
        assertEquals(OptionalInt.of(2), graph.tier(4));
        assertEquals(OptionalInt.empty(), graph.tier(99));
    }

    @Test
    void unknownDependenciesAreIgnored() {
        QuestGraph graph = QuestGraph.build(List.of(node(1, 77L)));
        assertEquals(OptionalInt.of(0), graph.depth(1));
    }

    @Test
    void cyclesTerminate() {
        QuestGraph graph = QuestGraph.build(List.of(node(1, 2L), node(2, 1L), node(3, 3L)));
        assertEquals(OptionalInt.of(1), graph.depth(1));
        assertEquals(OptionalInt.of(0), graph.depth(2));
        assertEquals(OptionalInt.of(0), graph.depth(3));
    }

    @Test
    void longChainsDoNotOverflowTheStack() {
        List<QuestGraph.Node> nodes = new ArrayList<>();
        nodes.add(node(1_000_000));
        for (long id = 999_999; id >= 980_000; id--) {
            nodes.add(node(id, id + 1));
        }
        QuestGraph graph = QuestGraph.build(nodes);
        assertEquals(OptionalInt.of(20_000), graph.depth(980_000));
        assertEquals(OptionalInt.of(5), graph.tier(980_000));
    }

    @Test
    void duplicateIdsKeepFirstOccurrence() {
        QuestGraph graph = QuestGraph.build(List.of(node(1), node(2, 1L),
                new QuestGraph.Node(1, "DUP", "Duplicate", List.of(2L), "dup")));
        assertEquals(2, graph.ordered().size());
        assertEquals("1", graph.ordered().get(0).code());
        assertEquals(OptionalInt.of(0), graph.depth(1));
    }

    @Test
    void frontierKeepsGraphOrderAndCarriesTiers() {
        QuestGraph graph = QuestGraph.build(List.of(node(10), node(11, 10L), node(12, 11L), node(13, 12L)));
        Set<Object> open = Set.of("h13", "h10", "h11");
        List<QuestRef> frontier = graph.frontier(open::contains);
        assertEquals(List.of(new QuestRef("A", "Quest 10", 1), new QuestRef("B", "Quest 11", 1),
                new QuestRef("D", "Quest 13", 2)), frontier);
    }

    @Test
    void emptyGraphHasEmptyFrontier() {
        assertEquals(List.of(), QuestGraph.build(List.of()).frontier(handle -> true));
    }

    @Test
    void plainTitleStripsFormattingAndFallsBackToCode() {
        assertEquals("Get Wood", QuestGraph.plainTitle("&a&lGet §rWood ", "0A1B"));
        assertEquals("0A1B", QuestGraph.plainTitle("&a  ", "0A1B"));
        assertEquals("0A1B", QuestGraph.plainTitle(null, "0A1B"));
        assertEquals("Rock & Roll", QuestGraph.plainTitle("Rock & Roll", "0A1B"));
    }
}
