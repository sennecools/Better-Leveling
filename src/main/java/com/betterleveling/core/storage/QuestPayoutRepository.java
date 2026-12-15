package com.betterleveling.core.storage;

import java.time.LocalDate;
import java.util.UUID;

public interface QuestPayoutRepository {

    /** False when (player, questId) was already paid; nothing is written then. */
    boolean insertIfAbsent(UUID player, String questId, int tier, long xp, LocalDate day, long paidAt);

    boolean exists(UUID player, String questId);
}
