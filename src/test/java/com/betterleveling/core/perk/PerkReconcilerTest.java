package com.betterleveling.core.perk;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PerkReconcilerTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void firstContactPreservesExistingExtrasAsAdmin() {
        PerkReconciler.Plan plan = PerkReconciler.plan(P, new PerkTargets(4, 1, 0), Optional.empty(),
                new ChunkExtras(10, 2), 5);
        assertEquals(new ChunkExtras(10, 2), plan.record().adminExtras());
        assertEquals(new ChunkExtras(14, 3), plan.write());
        assertEquals(plan.write(), plan.record().written());
        assertTrue(plan.changed());
    }

    @Test
    void externalChangeIsAttributedToAdminAndLevelBonusReapplied() {
        PerkGrantRecord grant = new PerkGrantRecord(P, new ChunkExtras(10, 2), new PerkTargets(4, 1, 0),
                new ChunkExtras(14, 3), 1);
        PerkReconciler.Plan plan = PerkReconciler.plan(P, new PerkTargets(6, 1, 0), Optional.of(grant),
                new ChunkExtras(20, 3), 2);
        assertEquals(new ChunkExtras(16, 2), plan.record().adminExtras());
        assertEquals(new ChunkExtras(22, 3), plan.write());
    }

    @Test
    void adminExtrasNeverGoNegative() {
        PerkGrantRecord grant = new PerkGrantRecord(P, new ChunkExtras(1, 0), new PerkTargets(4, 0, 0),
                new ChunkExtras(5, 0), 1);
        PerkReconciler.Plan plan = PerkReconciler.plan(P, new PerkTargets(4, 0, 0), Optional.of(grant),
                ChunkExtras.ZERO, 2);
        assertEquals(ChunkExtras.ZERO, plan.record().adminExtras());
        assertEquals(new ChunkExtras(4, 0), plan.write());
    }

    @Test
    void auditReportsInSyncDriftAndNoData() {
        PerkGrantRecord grant = new PerkGrantRecord(P, new ChunkExtras(1, 0), new PerkTargets(4, 0, 0),
                new ChunkExtras(5, 0), 1);
        PerkTargets bonus = new PerkTargets(4, 0, 0);
        assertEquals(PerkReport.Status.IN_SYNC,
                PerkReconciler.audit(P, bonus, Optional.of(grant), Optional.of(new ChunkExtras(5, 0))).status());
        assertEquals(PerkReport.Status.DRIFT,
                PerkReconciler.audit(P, bonus, Optional.of(grant), Optional.of(new ChunkExtras(6, 0))).status());
        assertEquals(PerkReport.Status.DRIFT,
                PerkReconciler.audit(P, new PerkTargets(6, 0, 0), Optional.of(grant),
                        Optional.of(new ChunkExtras(5, 0))).status());
        assertEquals(PerkReport.Status.NO_DATA,
                PerkReconciler.audit(P, bonus, Optional.of(grant), Optional.empty()).status());
    }

    @Test
    void revertRecordsActualButKeepsAdmin() {
        PerkReconciler.Plan plan = PerkReconciler.plan(P, new PerkTargets(2, 0, 0), Optional.empty(),
                new ChunkExtras(3, 0), 1);
        PerkGrantRecord reverted = PerkReconciler.revert(plan.record(), new ChunkExtras(3, 0), 2);
        assertEquals(new ChunkExtras(3, 0), reverted.written());
        PerkReconciler.Plan retry = PerkReconciler.plan(P, new PerkTargets(2, 0, 0), Optional.of(reverted),
                new ChunkExtras(3, 0), 3);
        assertEquals(new ChunkExtras(3, 0), retry.record().adminExtras());
        assertEquals(new ChunkExtras(5, 0), retry.write());
        assertFalse(PerkReconciler.plan(P, new PerkTargets(2, 0, 0), Optional.of(retry.record()),
                new ChunkExtras(5, 0), 4).changed());
    }
}
