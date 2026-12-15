package com.betterleveling.core.daily;

import java.util.List;

/** Snapshot taken on the main thread and handed into a transaction for generation. */
public record DailyContext(boolean cobblemon, boolean ftbQuests, List<QuestRef> questFrontier) {

    public DailyContext {
        questFrontier = List.copyOf(questFrontier);
    }

    public boolean supports(ChallengeType type) {
        return switch (type.requirement()) {
            case NONE -> true;
            case COBBLEMON -> cobblemon;
            case FTB_QUESTS -> ftbQuests && !questFrontier.isEmpty();
        };
    }
}
