package com.betterleveling.core.service;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.ProgressionRecord;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Committed state of one player; today, xpToday and loginStreak are only loaded while the player is online. */
public record PlayerSnapshot(ProgressionRecord progression, PlayerProgressionView view, Loadout loadout,
                             List<OwnedCosmetic> owned, Optional<DailyDay> today, Optional<DailyXpTotals> xpToday,
                             int loginStreak) {

    public PlayerSnapshot {
        Objects.requireNonNull(progression, "progression");
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(loadout, "loadout");
        owned = List.copyOf(owned);
        Objects.requireNonNull(today, "today");
        Objects.requireNonNull(xpToday, "xpToday");
        if (loginStreak < 0) {
            throw new IllegalArgumentException("loginStreak must not be negative");
        }
    }
}
