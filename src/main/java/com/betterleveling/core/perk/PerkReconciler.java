package com.betterleveling.core.perk;

import java.util.Optional;
import java.util.UUID;

/** Pure perk math; the only definition of "preserve extras". CONTRACTS.md section 10. */
public final class PerkReconciler {

    /** record is persisted BEFORE write is sent to FTB Chunks; changed is false when actual already equals write. */
    public record Plan(PerkGrantRecord record, ChunkExtras write, boolean changed) {
    }

    private PerkReconciler() {
    }

    public static Plan plan(UUID player, PerkTargets levelBonus, Optional<PerkGrantRecord> grant, ChunkExtras actual,
                            long now) {
        ChunkExtras admin = adminExtras(grant, actual);
        ChunkExtras expected = new ChunkExtras(
                Math.addExact(admin.claimChunks(), levelBonus.claimChunks()),
                Math.addExact(admin.forceLoadChunks(), levelBonus.forceLoadChunks()));
        boolean changed = !expected.equals(actual);
        PerkGrantRecord record = new PerkGrantRecord(player, admin, levelBonus, expected,
                changed ? Optional.of(actual) : Optional.empty(), now);
        return new Plan(record, expected, changed);
    }

    /** After a failed FTB write: keep the adjusted admin extras but record what is really there (confirmed). */
    public static PerkGrantRecord revert(PerkGrantRecord planned, ChunkExtras actual, long now) {
        return planned.withWritten(actual, now);
    }

    public static PerkReport audit(UUID player, PerkTargets levelBonus, Optional<PerkGrantRecord> grant,
                                   Optional<ChunkExtras> actual) {
        if (actual.isEmpty()) {
            ChunkExtras admin = grant.map(PerkGrantRecord::adminExtras).orElse(ChunkExtras.ZERO);
            ChunkExtras expected = new ChunkExtras(admin.claimChunks() + levelBonus.claimChunks(),
                    admin.forceLoadChunks() + levelBonus.forceLoadChunks());
            return new PerkReport(PerkReport.Status.NO_DATA, levelBonus, admin, expected, actual);
        }
        Plan plan = plan(player, levelBonus, grant, actual.get(), 0L);
        boolean inSync = grant.isPresent() && !plan.changed()
                && plan.record().adminExtras().equals(grant.get().adminExtras());
        return new PerkReport(inSync ? PerkReport.Status.IN_SYNC : PerkReport.Status.DRIFT, levelBonus,
                plan.record().adminExtras(), plan.write(), actual);
    }

    private static ChunkExtras adminExtras(Optional<PerkGrantRecord> grant, ChunkExtras actual) {
        if (grant.isEmpty()) {
            return actual;
        }
        PerkGrantRecord g = grant.get();
        // Unavoidable ambiguity: an admin resetting extras to exactly preWrite before confirmation reads as an unsaved write.
        ChunkExtras baseline = g.preWrite().filter(actual::equals).orElse(g.written());
        int claims = g.adminExtras().claimChunks() + actual.claimChunks() - baseline.claimChunks();
        int force = g.adminExtras().forceLoadChunks() + actual.forceLoadChunks() - baseline.forceLoadChunks();
        return new ChunkExtras(Math.max(0, claims), Math.max(0, force));
    }
}
