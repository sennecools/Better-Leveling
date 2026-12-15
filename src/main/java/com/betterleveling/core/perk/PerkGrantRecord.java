package com.betterleveling.core.perk;

import com.betterleveling.core.Checks;

import java.util.Objects;
import java.util.UUID;

/** Row of perk_grants: admin extras, last level grants and what was last written to FTB Chunks. */
public record PerkGrantRecord(UUID player, ChunkExtras adminExtras, PerkTargets levelGrants, ChunkExtras written,
                              long updatedAt) {

    public PerkGrantRecord {
        Checks.uuid(player, "player");
        Objects.requireNonNull(adminExtras, "adminExtras");
        Objects.requireNonNull(levelGrants, "levelGrants");
        Objects.requireNonNull(written, "written");
    }

    public PerkGrantRecord withWritten(ChunkExtras value, long now) {
        return new PerkGrantRecord(player, adminExtras, levelGrants, value, now);
    }
}
