package com.betterleveling.core.daily;

import java.util.List;
import java.util.UUID;

/** Main thread only. Implemented by integration.quests.FtbQuestsIntegration. */
@FunctionalInterface
public interface QuestFrontierProvider {

    /** Quests with !completed && dependencies complete && visible && !excluded, stable order; empty when none. */
    List<QuestRef> frontier(UUID player);

    static QuestFrontierProvider none() {
        return player -> List.of();
    }
}
