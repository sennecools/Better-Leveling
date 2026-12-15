package com.betterleveling.core.daily;

import com.betterleveling.core.Checks;

import java.util.Objects;

/** One challenge slot; target and required semantics per ChallengeType in CONTRACTS.md 8. */
public record DailyAssignment(int slot, String templateId, ChallengeType type, String target, String description,
                              int required, int progress, boolean bonus, long xpReward, long coinReward,
                              boolean paid) {

    public static final String QUEST_TEMPLATE_ID = "quest";

    public DailyAssignment {
        Checks.nonNegative(slot, "slot");
        Checks.id(templateId, "templateId");
        Objects.requireNonNull(type, "type");
        Checks.notBlank(target, "target");
        Checks.notBlank(description, "description");
        Checks.positive(required, "required");
        Checks.range(progress, 0, required, "progress");
        Checks.nonNegative(xpReward, "xpReward");
        Checks.nonNegative(coinReward, "coinReward");
        if (paid && progress < required) {
            throw new IllegalArgumentException("paid requires completion");
        }
    }

    public boolean completed() {
        return progress >= required;
    }

    /** Adds and clamps to required. */
    public DailyAssignment withAddedProgress(int amount) {
        int next = (int) Math.min(required, (long) progress + Checks.nonNegative(amount, "amount"));
        return new DailyAssignment(slot, templateId, type, target, description, required, next, bonus, xpReward,
                coinReward, paid);
    }

    public DailyAssignment markPaid() {
        return new DailyAssignment(slot, templateId, type, target, description, required, progress, bonus, xpReward,
                coinReward, true);
    }
}
