package com.betterleveling.ui;

import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BonusChoicesTest {

    private static DailyAssignment assignment(int slot, boolean bonus, int progress) {
        return new DailyAssignment(slot, "t" + slot, ChallengeType.MINE_BLOCK, "*", "Mine", 2, progress, bonus, 1, 0,
                false);
    }

    private static DailyDay day(DailyAssignment... assignments) {
        return new DailyDay(new UUID(0, 1), LocalDate.of(2026, 12, 15), 0, true, List.of(assignments));
    }

    @Test
    void allChoicesStayOpenUntilOneBonusCompletes() {
        DailyAssignment regular = assignment(0, false, 2);
        DailyAssignment choice = assignment(1, true, 1);
        assertFalse(BonusChoices.closed(day(regular, choice), choice));
    }

    @Test
    void completedBonusClosesOnlyTheOtherBonusChoices() {
        DailyAssignment regular = assignment(0, false, 0);
        DailyAssignment chosen = assignment(1, true, 2);
        DailyAssignment other = assignment(2, true, 1);
        DailyDay day = day(regular, chosen, other);
        assertTrue(BonusChoices.closed(day, other));
        assertFalse(BonusChoices.closed(day, chosen));
        assertFalse(BonusChoices.closed(day, regular));
    }
}
