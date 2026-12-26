package com.betterleveling.ui;

import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChallengeLoreTest {

    private static final DailyConfig CONFIG = config(Map.of("hard", new DailyConfig.Reward(90, 15_000)));

    private static DailyConfig config(Map<String, DailyConfig.Reward> tierRewards) {
        return new DailyConfig("UTC", 2, 1, 1, 0, 0, 0, 0, 1, 7, List.of(
                template("easygoing", null), template("tough", "hard"), template("brutal", "expert")), tierRewards);
    }

    private static ChallengeTemplate template(String id, String tier) {
        return new ChallengeTemplate(id, ChallengeType.MINE_BLOCK, "*", 10, 1, "Mine", tier, null, null);
    }

    private static DailyAssignment assignment(String templateId, ChallengeType type, boolean bonus, long xp) {
        return new DailyAssignment(0, templateId, type, "*", "Mine", 20_000, 1_500, bonus, xp, 0, false);
    }

    private static Optional<String> tier(String templateId, ChallengeType type, boolean bonus) {
        return ChallengeLore.tier(CONFIG, assignment(templateId, type, bonus, 1));
    }

    @Test
    void keepsProgressUngroupedForBetterUi() {
        assertEquals("1500 / 20000", ChallengeLore.progress(assignment("tough", ChallengeType.MINE_BLOCK, false, 1)));
    }

    @Test
    void groupsTheSavedXpRewardInsteadOfTheConfiguredOne() {
        assertEquals("Reward: 35 XP", ChallengeLore.xpReward(assignment("tough", ChallengeType.MINE_BLOCK, false, 35)));
        assertEquals("Reward: 1,234,567 XP",
                ChallengeLore.xpReward(assignment("tough", ChallengeType.MINE_BLOCK, false, 1_234_567)));
    }

    @Test
    void namesTheTierOfRegularChallenges() {
        assertEquals(Optional.of("Tier: Medium"), tier("easygoing", ChallengeType.MINE_BLOCK, false));
        assertEquals(Optional.of("Tier: Hard"), tier("tough", ChallengeType.MINE_BLOCK, false));
        assertEquals(Optional.of("Tier: Expert"), tier("brutal", ChallengeType.MINE_BLOCK, false));
    }

    @Test
    void bonusesHaveNoTier() {
        assertEquals(Optional.empty(), tier("brutal", ChallengeType.MINE_BLOCK, true));
        assertEquals(Optional.empty(), tier(DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST, true));
    }

    @Test
    void questsHaveNoTier() {
        assertEquals(Optional.empty(), tier(DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST, false));
    }

    @Test
    void flatRewardConfigsHaveNoTier() {
        assertEquals(Optional.empty(),
                ChallengeLore.tier(config(Map.of()), assignment("tough", ChallengeType.MINE_BLOCK, false, 1)));
    }
}
