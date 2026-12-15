package com.betterleveling.core.progression;

import com.betterleveling.core.Checks;

import java.util.UUID;

/** Row of player_progression. New players start at level 1, xp 0. Timestamps are epoch millis UTC. */
public record ProgressionRecord(UUID player, String lastKnownName, int level, long xp, long totalXp, long createdAt,
                                long updatedAt) {

    public ProgressionRecord {
        Checks.uuid(player, "player");
        Checks.notBlank(lastKnownName, "lastKnownName");
        Checks.positive(level, "level");
        Checks.nonNegative(xp, "xp");
        Checks.nonNegative(totalXp, "totalXp");
    }

    public static ProgressionRecord newPlayer(UUID player, String name, long now) {
        return new ProgressionRecord(player, name, 1, 0, 0, now, now);
    }

    public ProgressionRecord withProgress(LevelProgress progress, long addedTotalXp, long now) {
        return new ProgressionRecord(player, lastKnownName, progress.level(), progress.xp(),
                Math.addExact(totalXp, addedTotalXp), createdAt, now);
    }

    public ProgressionRecord withName(String name, long now) {
        return new ProgressionRecord(player, name, level, xp, totalXp, createdAt, now);
    }
}
