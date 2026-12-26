package com.betterleveling.core.config;

import com.betterleveling.core.Checks;
import com.betterleveling.core.progression.XpSource;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** sourceDailyCaps holds every XpSource except ADMIN; globalDailyCap applies to the sources with globalCapped(). */
public record XpConfig(long globalDailyCap, Map<XpSource, Long> sourceDailyCaps, long loginXp,
                       ActiveTimeXp activeTime, QuestXp quests, long dailyChallengeXp, long dailyBonusXp,
                       MiningXp mining, CombatXp combat, CobblemonXp cobblemon) {

    public XpConfig {
        Checks.nonNegative(globalDailyCap, "globalDailyCap");
        EnumMap<XpSource, Long> caps = new EnumMap<>(XpSource.class);
        caps.putAll(sourceDailyCaps);
        for (XpSource source : XpSource.values()) {
            if (source.capped() != caps.containsKey(source)) {
                throw new IllegalArgumentException("sourceDailyCaps must hold exactly the capped sources: " + source);
            }
        }
        caps.values().forEach(cap -> Checks.nonNegative(cap, "source cap"));
        sourceDailyCaps = Map.copyOf(caps);
        Checks.nonNegative(loginXp, "loginXp");
        Objects.requireNonNull(activeTime, "activeTime");
        Objects.requireNonNull(quests, "quests");
        Checks.nonNegative(dailyChallengeXp, "dailyChallengeXp");
        Checks.nonNegative(dailyBonusXp, "dailyBonusXp");
        Objects.requireNonNull(mining, "mining");
        Objects.requireNonNull(combat, "combat");
        Objects.requireNonNull(cobblemon, "cobblemon");
    }

    public long dailyCap(XpSource source) {
        return source.capped() ? sourceDailyCaps.get(source) : Long.MAX_VALUE;
    }

    public static XpConfig defaults() {
        return new XpConfig(650, Map.of(
                XpSource.LOGIN, 20L,
                XpSource.ACTIVE_TIME, 120L,
                XpSource.QUEST, 160L,
                XpSource.DAILY_CHALLENGE, 300L,
                XpSource.DAILY_BONUS, 100L,
                XpSource.MINING, 60L,
                XpSource.COMBAT, 60L,
                XpSource.COBBLEMON, 100L),
                20, ActiveTimeXp.defaults(), QuestXp.defaults(), 35, 100,
                MiningXp.defaults(), CombatXp.defaults(), CobblemonXp.defaults());
    }
}
