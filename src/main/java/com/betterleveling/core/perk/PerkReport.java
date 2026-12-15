package com.betterleveling.core.perk;

import java.util.Objects;
import java.util.Optional;

/** Audit or reconcile outcome shown by /level perks. */
public record PerkReport(Status status, PerkTargets levelBonus, ChunkExtras adminExtras, ChunkExtras expected,
                         Optional<ChunkExtras> actual) {

    public enum Status {
        IN_SYNC,
        DRIFT,
        APPLIED,
        NO_DATA,
        UNAVAILABLE,
        FAILED
    }

    public PerkReport {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(levelBonus, "levelBonus");
        Objects.requireNonNull(adminExtras, "adminExtras");
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(actual, "actual");
    }
}
