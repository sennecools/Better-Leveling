package com.betterleveling.core.feedback;

import java.util.OptionalInt;
import java.util.UUID;

/** Main thread only; transient BossBar tracking of one daily slot. Implemented by presentation.Presentation. */
public interface ChallengeTracker {

    void track(UUID player, int slot);

    void untrack(UUID player);

    OptionalInt tracked(UUID player);
}
