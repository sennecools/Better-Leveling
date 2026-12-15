package com.betterleveling.command;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.perk.PerkTargets;

import java.util.List;

final class PerkReportText {

    private PerkReportText() {
    }

    static List<String> lines(String player, PerkReport report) {
        PerkTargets bonus = report.levelBonus();
        return List.of(
                "Perks for " + player + ": " + status(report.status()),
                "Level bonus: " + bonus.claimChunks() + " claim chunks, " + bonus.forceLoadChunks()
                        + " force-load chunks, " + bonus.homes() + " homes",
                "Admin extras: " + chunks(report.adminExtras()),
                "Expected: " + chunks(report.expected()),
                "Actual: " + report.actual().map(PerkReportText::chunks).orElse("unknown"));
    }

    private static String status(PerkReport.Status status) {
        return switch (status) {
            case IN_SYNC -> "in sync";
            case DRIFT -> "out of sync, run reconcile";
            case APPLIED -> "applied";
            case NO_DATA -> "no claim data yet";
            case UNAVAILABLE -> "claim integration unavailable";
            case FAILED -> "failed, see the server log";
        };
    }

    private static String chunks(ChunkExtras extras) {
        return extras.claimChunks() + " claim / " + extras.forceLoadChunks() + " force-load chunks";
    }
}
