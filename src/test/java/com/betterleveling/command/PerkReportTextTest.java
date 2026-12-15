package com.betterleveling.command;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.perk.PerkTargets;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerkReportTextTest {

    private static PerkReport report(PerkReport.Status status, Optional<ChunkExtras> actual) {
        return new PerkReport(status, new PerkTargets(4, 1, 2), new ChunkExtras(3, 0), new ChunkExtras(7, 1), actual);
    }

    @Test
    void listsBonusExtrasExpectedAndActual() {
        assertEquals(List.of(
                        "Perks for Alex: out of sync, run reconcile",
                        "Level bonus: 4 claim chunks, 1 force-load chunks, 2 homes",
                        "Admin extras: 3 claim / 0 force-load chunks",
                        "Expected: 7 claim / 1 force-load chunks",
                        "Actual: 5 claim / 1 force-load chunks"),
                PerkReportText.lines("Alex", report(PerkReport.Status.DRIFT, Optional.of(new ChunkExtras(5, 1)))));
    }

    @Test
    void reportsUnknownActualValues() {
        assertEquals("Actual: unknown",
                PerkReportText.lines("Alex", report(PerkReport.Status.NO_DATA, Optional.empty())).getLast());
    }
}
