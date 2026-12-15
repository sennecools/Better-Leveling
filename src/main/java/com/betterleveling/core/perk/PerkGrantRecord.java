package com.betterleveling.core.perk;

import com.betterleveling.core.Checks;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Row of perk_grants; preWrite holds the actual extras read before a planned, not yet confirmed write. */
public record PerkGrantRecord(UUID player, ChunkExtras adminExtras, PerkTargets levelGrants, ChunkExtras written,
                              Optional<ChunkExtras> preWrite, long updatedAt) {

    public PerkGrantRecord {
        Checks.uuid(player, "player");
        Objects.requireNonNull(adminExtras, "adminExtras");
        Objects.requireNonNull(levelGrants, "levelGrants");
        Objects.requireNonNull(written, "written");
        Objects.requireNonNull(preWrite, "preWrite");
        if (preWrite.filter(written::equals).isPresent()) {
            throw new IllegalArgumentException("preWrite must differ from written");
        }
    }

    /** A confirmed row: no write pending. */
    public PerkGrantRecord(UUID player, ChunkExtras adminExtras, PerkTargets levelGrants, ChunkExtras written,
                           long updatedAt) {
        this(player, adminExtras, levelGrants, written, Optional.empty(), updatedAt);
    }

    /** Records value as confirmed in FTB Chunks; clears any pending pre-write values. */
    public PerkGrantRecord withWritten(ChunkExtras value, long now) {
        return new PerkGrantRecord(player, adminExtras, levelGrants, value, Optional.empty(), now);
    }
}
