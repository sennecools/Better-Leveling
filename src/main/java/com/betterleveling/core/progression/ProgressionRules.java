package com.betterleveling.core.progression;

import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.StarTier;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.perk.PerkTargets;

import java.util.List;
import java.util.Optional;

/** Pure, immutable, thread-safe. Implemented by progression.ConfiguredProgressionRules. CONTRACTS.md section 6. */
public interface ProgressionRules {

    int maxLevel();

    /** base + linear*L + floor(quadraticPermille*L*L/1000) for 1 <= level < maxLevel; 0 at or above maxLevel. */
    long xpForNextLevel(int level);

    /** min(level / levelsPerStar, last star tier). */
    int star(int level);

    StarTier starTier(int star);

    /** "[" + starTier(star(level)).icon() + level + "]", e.g. "[★12]". */
    String formattedStar(int level);

    /** Base XP the event is worth before caps; empty when it grants none (incl. crafting and pickups). */
    Optional<XpClaim> claimFor(GameplayEvent event);

    /** today must not yet include this claim; ADMIN is never limited except by MAX_LEVEL. */
    XpDecision decide(XpClaim claim, int currentLevel, DailyXpTotals today);

    /** Adds granted XP, levelling up repeatedly; surplus at maxLevel is discarded. */
    LevelProgress addXp(int level, long xp, long granted);

    /** Sum of all milestone perk bonuses with milestone.level() <= level. */
    PerkTargets perkTargets(int level);

    /** Milestones with fromExclusive < level <= toInclusive, ascending; empty when toInclusive <= fromExclusive. */
    List<LevelMilestone> milestonesBetween(int fromExclusive, int toInclusive);
}
