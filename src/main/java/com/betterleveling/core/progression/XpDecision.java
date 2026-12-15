package com.betterleveling.core.progression;

import com.betterleveling.core.Checks;

import java.util.Objects;

/** Outcome of cap evaluation; granted is what gets added to progression and the ledger. */
public record XpDecision(XpClaim claim, long granted, Limit limit) {

    public enum Limit {
        NONE,
        DIMINISHED,
        SOURCE_CAP,
        GLOBAL_CAP,
        MAX_LEVEL
    }

    public XpDecision {
        Objects.requireNonNull(claim, "claim");
        Objects.requireNonNull(limit, "limit");
        Checks.nonNegative(granted, "granted");
        if (granted > claim.amount()) {
            throw new IllegalArgumentException("granted exceeds claim");
        }
        if ((limit == Limit.NONE) != (granted == claim.amount())) {
            throw new IllegalArgumentException("limit NONE exactly when the full claim is granted");
        }
    }
}
