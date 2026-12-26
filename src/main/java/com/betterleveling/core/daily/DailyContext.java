package com.betterleveling.core.daily;

import com.betterleveling.core.Checks;

import java.util.List;

/** Snapshot taken on the main thread; the transaction that generates sets the player's level. */
public record DailyContext(boolean cobblemon, boolean ftbQuests, List<QuestRef> questFrontier, int level) {

    public DailyContext {
        questFrontier = List.copyOf(questFrontier);
        Checks.positive(level, "level");
    }

    public DailyContext(boolean cobblemon, boolean ftbQuests, List<QuestRef> questFrontier) {
        this(cobblemon, ftbQuests, questFrontier, 1);
    }

    public DailyContext withLevel(int level) {
        return new DailyContext(cobblemon, ftbQuests, questFrontier, level);
    }

    public boolean supports(ChallengeType type) {
        return switch (type.requirement()) {
            case NONE -> true;
            case COBBLEMON -> cobblemon;
            case FTB_QUESTS -> ftbQuests && !questFrontier.isEmpty();
        };
    }
}
