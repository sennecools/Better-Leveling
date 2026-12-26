package com.betterleveling.ui;

import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;

import java.util.Locale;
import java.util.Optional;

/** Lore text shared by the challenge icons of the Today and Daily Challenges menus. */
final class ChallengeLore {

    private ChallengeLore() {
    }

    /** Never grouped: Better-UI only reads plain digits as progress. */
    static String progress(DailyAssignment assignment) {
        return assignment.progress() + " / " + assignment.required();
    }

    static String xpReward(DailyAssignment assignment) {
        return "Reward: " + String.format(Locale.ROOT, "%,d", assignment.xpReward()) + " XP";
    }

    /** Empty when the tier does not set the reward: bonuses, quests and configs without tierRewards pay a flat one. */
    static Optional<String> tier(DailyConfig config, DailyAssignment assignment) {
        if (assignment.bonus() || assignment.type() == ChallengeType.COMPLETE_QUEST || config.tierRewards().isEmpty()) {
            return Optional.empty();
        }
        String tier = config.tierFor(assignment.templateId());
        return Optional.of("Tier: " + Character.toUpperCase(tier.charAt(0)) + tier.substring(1));
    }
}
