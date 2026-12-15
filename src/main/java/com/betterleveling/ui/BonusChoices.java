package com.betterleveling.ui;

import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;

/** Only the first completed bonus of a day is paid; the other choices close. */
final class BonusChoices {

    private BonusChoices() {
    }

    static boolean closed(DailyDay day, DailyAssignment assignment) {
        return assignment.bonus() && !assignment.completed()
                && day.assignments().stream().anyMatch(a -> a.bonus() && a.completed());
    }
}
