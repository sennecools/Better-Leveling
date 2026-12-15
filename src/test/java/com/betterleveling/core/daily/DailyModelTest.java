package com.betterleveling.core.daily;

import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailyModelTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);

    private static DailyAssignment a(int slot, boolean bonus) {
        return new DailyAssignment(slot, "mine_any", ChallengeType.MINE_BLOCK, "*", "Mine", 10, 0, bonus,
                35, 0, false);
    }

    @Test
    void progressClampsAndPaidRequiresCompletion() {
        DailyAssignment done = a(0, false).withAddedProgress(50);
        assertEquals(10, done.progress());
        assertTrue(done.completed());
        assertTrue(done.markPaid().paid());
        assertThrows(IllegalArgumentException.class, () -> a(0, false).markPaid());
    }

    @Test
    void daySortsSlotsAndTracksBonus() {
        DailyDay day = new DailyDay(P, DAY, 0, false, List.of(a(2, false), a(0, false), a(1, false)));
        assertEquals(List.of(0, 1, 2), day.assignments().stream().map(DailyAssignment::slot).toList());
        DailyDay withBonus = day.with(a(3, true));
        assertTrue(withBonus.bonusPurchased());
        assertThrows(IllegalArgumentException.class, () -> new DailyDay(P, DAY, 0, true, List.of(a(0, false))));
        assertThrows(IllegalArgumentException.class, () -> new DailyDay(P, DAY, 0, false, List.of(a(0, false),
                a(0, false))));
    }

    @Test
    void contextSupportsByRequirement() {
        DailyContext none = new DailyContext(false, true, List.of());
        assertTrue(none.supports(ChallengeType.MINE_BLOCK));
        assertEquals(false, none.supports(ChallengeType.CATCH_POKEMON));
        assertEquals(false, none.supports(ChallengeType.COMPLETE_QUEST));
        DailyContext quests = new DailyContext(false, true, List.of(new QuestRef("ABC", "Title", 1)));
        assertTrue(quests.supports(ChallengeType.COMPLETE_QUEST));
    }

    @Test
    void eventsMapToChallengeTypes() {
        assertEquals(List.of(ChallengeType.DEFEAT_NPC),
                DailyPlanner.matchableBy(new GameplayEvent.PokemonBattleWon(P, BattleKind.NPC)));
        assertEquals(List.of(ChallengeType.CATCH_POKEMON, ChallengeType.CATCH_TYPE),
                DailyPlanner.matchableBy(new GameplayEvent.PokemonCaught(P, "cobblemon:pikachu", List.of("electric"),
                        false)));
        assertEquals(List.of(), DailyPlanner.matchableBy(new GameplayEvent.PlayerLeft(P)));
    }

    @Test
    void seedDependsOnSalt() {
        assertEquals(DailyPlanner.seed(P, DAY, 0), DailyPlanner.seed(P, DAY, 0));
        assertNotEquals(DailyPlanner.seed(P, DAY, 0), DailyPlanner.seed(P, DAY, 1));
    }
}
