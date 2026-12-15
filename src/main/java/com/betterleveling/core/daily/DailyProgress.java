package com.betterleveling.core.daily;

import java.util.List;
import java.util.Objects;

/** Result of applying one event; newlyCompleted are assignments that crossed into completion and are unpaid. */
public record DailyProgress(DailyDay day, List<DailyAssignment> newlyCompleted) {

    public DailyProgress {
        Objects.requireNonNull(day, "day");
        newlyCompleted = List.copyOf(newlyCompleted);
    }
}
