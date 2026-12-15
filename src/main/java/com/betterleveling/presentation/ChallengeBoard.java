package com.betterleveling.presentation;

import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/** Which daily slot each player tracks and when a completed one disappears. */
final class ChallengeBoard {

    static final int HIDE_AFTER_TICKS = 100;

    private static final long NEVER = Long.MAX_VALUE;

    private static final class Entry {
        private DailyDay day;
        private OptionalInt slot = OptionalInt.empty();
        private long hideAt = NEVER;
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    void track(UUID player, int slot, long tick) {
        Entry entry = entries.computeIfAbsent(player, ignored -> new Entry());
        entry.slot = OptionalInt.of(slot);
        entry.hideAt = NEVER;
        refresh(entry, tick);
    }

    void untrack(UUID player) {
        Entry entry = entries.get(player);
        if (entry != null) {
            untrack(entry);
        }
    }

    OptionalInt tracked(UUID player) {
        Entry entry = entries.get(player);
        return entry == null ? OptionalInt.empty() : entry.slot;
    }

    void update(DailyDay day, long tick) {
        Entry entry = entries.computeIfAbsent(day.player(), ignored -> new Entry());
        entry.day = day;
        refresh(entry, tick);
    }

    Optional<DailyAssignment> shown(UUID player) {
        Entry entry = entries.get(player);
        if (entry == null || entry.day == null || entry.slot.isEmpty()) {
            return Optional.empty();
        }
        return entry.day.slot(entry.slot.getAsInt());
    }

    /** Untracks completed slots whose display time ran out and returns their players. */
    List<UUID> expire(long tick) {
        List<UUID> expired = new ArrayList<>();
        entries.forEach((player, entry) -> {
            if (entry.hideAt <= tick) {
                untrack(entry);
                expired.add(player);
            }
        });
        return expired;
    }

    static String title(DailyAssignment assignment, Optional<String> paused) {
        String title = assignment.description() + " (" + assignment.progress() + "/" + assignment.required() + ")";
        return assignment.completed() ? title : paused.map(notice -> title + " - " + notice).orElse(title);
    }

    void drop(UUID player) {
        entries.remove(player);
    }

    void clear() {
        entries.clear();
    }

    private static void refresh(Entry entry, long tick) {
        if (entry.day == null || entry.slot.isEmpty()) {
            return;
        }
        Optional<DailyAssignment> assignment = entry.day.slot(entry.slot.getAsInt());
        if (assignment.isEmpty()) {
            untrack(entry);
        } else if (!assignment.get().completed()) {
            entry.hideAt = NEVER;
        } else if (entry.hideAt == NEVER) {
            entry.hideAt = tick + HIDE_AFTER_TICKS;
        }
    }

    private static void untrack(Entry entry) {
        entry.slot = OptionalInt.empty();
        entry.hideAt = NEVER;
    }
}
