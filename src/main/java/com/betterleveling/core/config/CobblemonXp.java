package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

/** A shiny catch pays shinyCatchXp instead of catchXp. */
public record CobblemonXp(long catchXp, long shinyCatchXp, long newSpeciesXp, long wildBattleXp, long npcBattleXp,
                          long evolveXp, long hatchXp) {

    public CobblemonXp {
        Checks.nonNegative(catchXp, "catchXp");
        Checks.nonNegative(shinyCatchXp, "shinyCatchXp");
        Checks.nonNegative(newSpeciesXp, "newSpeciesXp");
        Checks.nonNegative(wildBattleXp, "wildBattleXp");
        Checks.nonNegative(npcBattleXp, "npcBattleXp");
        Checks.nonNegative(evolveXp, "evolveXp");
        Checks.nonNegative(hatchXp, "hatchXp");
    }

    public static CobblemonXp defaults() {
        return new CobblemonXp(4, 20, 10, 2, 8, 12, 6);
    }
}
