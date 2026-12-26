package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import com.betterleveling.core.daily.ChallengeType;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** resetZone defines the game day for dailies AND the XP ledger. Prices are SimpleEconomy minor units. */
public record DailyConfig(String resetZone, int picksPerDay, int rerollsPerDay, int freeRerollsPerDay, long rerollPrice,
                          long bonusPrice, long challengeCoins, long bonusCoins, int questChallengeWeight,
                          int retentionDays, List<ChallengeTemplate> templates,
                          Map<String, Reward> tierRewards) {

    public DailyConfig {
        ZoneId.of(Checks.notBlank(resetZone, "resetZone"));
        Checks.range(picksPerDay, 1, 9, "picksPerDay");
        Checks.nonNegative(rerollsPerDay, "rerollsPerDay");
        Checks.nonNegative(freeRerollsPerDay, "freeRerollsPerDay");
        Checks.nonNegative(rerollPrice, "rerollPrice");
        Checks.nonNegative(bonusPrice, "bonusPrice");
        Checks.nonNegative(challengeCoins, "challengeCoins");
        Checks.nonNegative(bonusCoins, "bonusCoins");
        Checks.nonNegative(questChallengeWeight, "questChallengeWeight");
        Checks.range(retentionDays, 1, 365, "retentionDays");
        templates = List.copyOf(templates);
        Checks.unique(templates.stream().map(ChallengeTemplate::id).toList(), "template ids");
        long generic = templates.stream().filter(t -> t.type().requirement()
                == ChallengeType.Requirement.NONE).count();
        if (generic < picksPerDay + 1) {
            throw new IllegalArgumentException("need at least picksPerDay + 1 generic templates for fallback");
        }
        tierRewards = tierRewards == null ? Map.of() : Map.copyOf(tierRewards);
        tierRewards.keySet().forEach(ChallengeTemplate::checkTier);
    }

    public DailyConfig(String resetZone, int picksPerDay, int rerollsPerDay, int freeRerollsPerDay, long rerollPrice,
                       long bonusPrice, long challengeCoins, long bonusCoins, int questChallengeWeight,
                       int retentionDays, List<ChallengeTemplate> templates) {
        this(resetZone, picksPerDay, rerollsPerDay, freeRerollsPerDay, rerollPrice, bonusPrice, challengeCoins,
                bonusCoins, questChallengeWeight, retentionDays, templates, Map.of());
    }

    /** Replaces the flat xp.dailyChallengeXp and challengeCoins for one tier. */
    public record Reward(long xp, long coins) {

        public Reward {
            Checks.nonNegative(xp, "xp");
            Checks.nonNegative(coins, "coins");
        }
    }

    public ZoneId zone() {
        return ZoneId.of(resetZone);
    }

    /** Free rerolls are consumed first; rerollsPerDay counts the paid rerolls after them. */
    public int totalRerollsPerDay() {
        return Math.addExact(freeRerollsPerDay, rerollsPerDay);
    }

    public boolean isFreeReroll(int rerollsUsed) {
        return rerollsUsed < freeRerollsPerDay;
    }

    /** Ids without a template, such as generated quests, are medium. */
    public String tierFor(String templateId) {
        return templates.stream().filter(t -> t.id().equals(templateId)).map(ChallengeTemplate::tier).findFirst()
                .orElse(ChallengeTemplate.DEFAULT_TIER);
    }

    public static DailyConfig defaults() {
        return new DailyConfig("UTC", 3, 1, 1, 5_000, 25_000, 0, 15_000, 15, 7, DefaultContent.templates(), Map.of(
                "medium", new Reward(50, 7_500),
                "hard", new Reward(90, 15_000),
                "expert", new Reward(160, 30_000)));
    }
}
