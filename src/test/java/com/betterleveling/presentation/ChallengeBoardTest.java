package com.betterleveling.presentation;

import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChallengeBoardTest {

    private final ChallengeBoard board = new ChallengeBoard();
    private final UUID player = UUID.randomUUID();

    private DailyDay day(int progress) {
        return new DailyDay(player, LocalDate.of(2026, 12, 15), 0, false, List.of(new DailyAssignment(0, "mine_any",
                ChallengeType.MINE_BLOCK, "*", "Mine blocks", 10, progress, false, 1, 0, false)));
    }

    @Test
    void showsTheTrackedSlotOnceTheDayIsKnown() {
        board.track(player, 0, 0);
        assertTrue(board.shown(player).isEmpty());

        board.update(day(3), 1);

        assertEquals(3, board.shown(player).orElseThrow().progress());
        assertEquals(OptionalInt.of(0), board.tracked(player));
    }

    @Test
    void hidesAHundredTicksAfterCompletion() {
        board.update(day(3), 0);
        board.track(player, 0, 0);
        board.update(day(10), 50);
        board.update(day(10), 90);

        assertEquals(List.of(), board.expire(149));
        assertEquals(List.of(player), board.expire(150));
        assertEquals(OptionalInt.empty(), board.tracked(player));
        assertTrue(board.shown(player).isEmpty());
    }

    @Test
    void cancelsTheHideTimerWhenTheSlotIsNoLongerComplete() {
        board.update(day(10), 0);
        board.track(player, 0, 0);
        board.update(day(0), 10);

        assertEquals(List.of(), board.expire(1_000));
        assertEquals(OptionalInt.of(0), board.tracked(player));
    }

    @Test
    void refusesSlotsTheDayDoesNotHave() {
        board.update(day(0), 0);
        board.track(player, 4, 0);

        assertEquals(OptionalInt.empty(), board.tracked(player));
    }

    @Test
    void untracksAndDrops() {
        board.update(day(0), 0);
        board.track(player, 0, 0);
        board.untrack(player);
        assertTrue(board.shown(player).isEmpty());

        board.track(player, 0, 0);
        board.drop(player);
        assertEquals(OptionalInt.empty(), board.tracked(player));
    }

    @Test
    void titleShowsProgressAndThePausedReason() {
        DailyAssignment running = day(3).slot(0).orElseThrow();
        assertEquals("Mine blocks (3/10)", ChallengeBoard.title(running, Optional.empty()));
        assertEquals("Mine blocks (3/10) - Progress paused: Creative mode",
                ChallengeBoard.title(running, Optional.of("Progress paused: Creative mode")));
        DailyAssignment done = day(10).slot(0).orElseThrow();
        assertEquals("Mine blocks (10/10)", ChallengeBoard.title(done, Optional.of("Progress paused: Creative mode")));
    }
}
