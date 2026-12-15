package com.betterleveling.core.daily;

import com.betterleveling.core.Checks;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** A player's dailies for one game day; assignments sorted by slot, slots unique. */
public record DailyDay(UUID player, LocalDate day, int rerollsUsed, boolean bonusPurchased,
                       List<DailyAssignment> assignments) {

    public DailyDay {
        Checks.uuid(player, "player");
        Objects.requireNonNull(day, "day");
        Checks.nonNegative(rerollsUsed, "rerollsUsed");
        List<DailyAssignment> sorted = new ArrayList<>(assignments);
        sorted.sort(Comparator.comparingInt(DailyAssignment::slot));
        Checks.unique(sorted.stream().map(DailyAssignment::slot).toList(), "slots");
        assignments = List.copyOf(sorted);
        if (bonusPurchased != assignments.stream().anyMatch(DailyAssignment::bonus)) {
            throw new IllegalArgumentException("bonusPurchased must match presence of a bonus assignment");
        }
    }

    public Optional<DailyAssignment> slot(int slot) {
        return assignments.stream().filter(a -> a.slot() == slot).findFirst();
    }

    /** Replaces the assignment with the same slot, or adds it. */
    public DailyDay with(DailyAssignment assignment) {
        List<DailyAssignment> next = new ArrayList<>(assignments.size() + 1);
        for (DailyAssignment a : assignments) {
            if (a.slot() != assignment.slot()) {
                next.add(a);
            }
        }
        next.add(assignment);
        boolean bonus = next.stream().anyMatch(DailyAssignment::bonus);
        return new DailyDay(player, day, rerollsUsed, bonus, next);
    }

    public DailyDay withRerollsUsed(int value) {
        return new DailyDay(player, day, value, bonusPurchased, assignments);
    }
}
