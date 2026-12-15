package com.betterleveling.core.daily;

import com.betterleveling.core.Checks;

/** A frontier quest: questId is the FTB hex code string, title is plain text. */
public record QuestRef(String questId, String title, int tier) {

    public QuestRef {
        Checks.notBlank(questId, "questId");
        Checks.notBlank(title, "title");
        Checks.positive(tier, "tier");
    }
}
