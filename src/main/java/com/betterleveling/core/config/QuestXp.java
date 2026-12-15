package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.util.List;

/** tierXp.get(tier - 1), tier clamped to 1..tierXp.size(); quests beyond all bands pay 0. */
public record QuestXp(List<Long> tierXp, List<DiminishingBand> diminishing) {

    public QuestXp {
        tierXp = List.copyOf(tierXp);
        if (tierXp.isEmpty()) {
            throw new IllegalArgumentException("tierXp must not be empty");
        }
        tierXp.forEach(xp -> Checks.positive(xp, "tierXp"));
        diminishing = List.copyOf(diminishing);
    }

    public static QuestXp defaults() {
        return new QuestXp(List.of(2L, 5L, 10L, 15L, 25L),
                List.of(new DiminishingBand(10, 100), new DiminishingBand(10, 50), new DiminishingBand(10, 20)));
    }
}
