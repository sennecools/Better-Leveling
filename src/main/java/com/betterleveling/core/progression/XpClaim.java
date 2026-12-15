package com.betterleveling.core.progression;

import com.betterleveling.core.Checks;

import java.util.Objects;

/** Requested XP before caps. */
public record XpClaim(XpSource source, long amount) {

    public XpClaim {
        Objects.requireNonNull(source, "source");
        Checks.positive(amount, "amount");
    }
}
