package com.betterleveling.core.feedback;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.Checks;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.progression.XpSource;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;

/** Committed facts published by the service to presentation on the main thread; order in CONTRACTS.md 11. */
public sealed interface Feedback {

    UUID player();

    record XpGained(UUID player, XpSource source, long xp) implements Feedback {
        public XpGained {
            Checks.uuid(player, "player");
            Objects.requireNonNull(source, "source");
            Checks.positive(xp, "xp");
        }
    }

    /** milestone is the level whose reward this is, only when it was paid right after that level-up. */
    record CoinsGained(UUID player, long amount, String display, OptionalInt milestone) implements Feedback {
        public CoinsGained {
            Checks.uuid(player, "player");
            Checks.positive(amount, "amount");
            Objects.requireNonNull(display, "display");
            Objects.requireNonNull(milestone, "milestone");
        }
    }

    record ChallengeCompleted(UUID player, DailyAssignment assignment) implements Feedback {
        public ChallengeCompleted {
            Checks.uuid(player, "player");
            Objects.requireNonNull(assignment, "assignment");
        }
    }

    /** newLevel > oldLevel; milestones are those reached by this change, ascending. */
    record LevelUp(UUID player, int oldLevel, int newLevel, List<LevelMilestone> milestones) implements Feedback {
        public LevelUp {
            Checks.uuid(player, "player");
            if (newLevel <= oldLevel) {
                throw new IllegalArgumentException("newLevel must exceed oldLevel");
            }
            milestones = List.copyOf(milestones);
        }
    }

    record CosmeticUnlocked(UUID player, String cosmeticId, CosmeticSource source) implements Feedback {
        public CosmeticUnlocked {
            Checks.uuid(player, "player");
            Checks.id(cosmeticId, "cosmeticId");
            Objects.requireNonNull(source, "source");
        }
    }

    /** Today's dailies after any change (generation, progress, reroll, bonus, reset). */
    record DailyUpdated(UUID player, DailyDay day) implements Feedback {
        public DailyUpdated {
            Checks.uuid(player, "player");
            Objects.requireNonNull(day, "day");
        }
    }

    /** Published after join load and after every view or loadout change; presentation caches it. */
    record PlayerStateChanged(UUID player, PlayerProgressionView view, Loadout loadout) implements Feedback {
        public PlayerStateChanged {
            Checks.uuid(player, "player");
            Objects.requireNonNull(view, "view");
            Objects.requireNonNull(loadout, "loadout");
        }
    }
}
