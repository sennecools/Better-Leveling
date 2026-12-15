package com.betterleveling.runtime;

import com.betterleveling.core.daily.QuestFrontierProvider;

import java.util.Objects;

/** The FTB Quests integration seen through core types only. */
record QuestHook(QuestFrontierProvider frontier, Runnable invalidate, AutoCloseable closer) {

    QuestHook {
        Objects.requireNonNull(frontier, "frontier");
        Objects.requireNonNull(invalidate, "invalidate");
        Objects.requireNonNull(closer, "closer");
    }
}
