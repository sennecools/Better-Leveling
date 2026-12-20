package com.betterleveling.service;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.ProgressionViews;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.core.service.RuleSet;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Immutable committed cache; CONTRACTS.md 12.2. */
record ServiceState(Map<UUID, PlayerEntry> players, Map<UUID, OnlineEntry> online, Map<String, UUID> names) {

    static final ServiceState EMPTY = new ServiceState(Map.of(), Map.of(), Map.of());

    record PlayerEntry(ProgressionRecord record, Loadout loadout, List<OwnedCosmetic> owned,
                       PlayerProgressionView view) {

        PlayerEntry {
            Objects.requireNonNull(record, "record");
            Objects.requireNonNull(loadout, "loadout");
            owned = List.copyOf(owned);
            Objects.requireNonNull(view, "view");
        }

        static PlayerEntry build(ProgressionRecord record, Loadout loadout, List<OwnedCosmetic> owned, RuleSet rules) {
            return new PlayerEntry(record, loadout, owned,
                    ProgressionViews.build(record, loadout, rules.cosmetics(), rules.progression()));
        }

        Set<String> ownedIds() {
            return owned.stream().map(OwnedCosmetic::cosmeticId).collect(Collectors.toUnmodifiableSet());
        }
    }

    record OnlineEntry(Optional<DailyDay> today, DailyXpTotals xpToday, int loginStreak) {

        OnlineEntry {
            Objects.requireNonNull(today, "today");
            Objects.requireNonNull(xpToday, "xpToday");
            if (loginStreak < 0) {
                throw new IllegalArgumentException("loginStreak must not be negative");
            }
        }
    }

    ServiceState {
        players = Map.copyOf(players);
        online = Map.copyOf(online);
        names = Map.copyOf(names);
    }

    static ServiceState of(Map<UUID, PlayerEntry> players) {
        return new ServiceState(players, Map.of(), index(players));
    }

    Optional<PlayerEntry> player(UUID player) {
        return Optional.ofNullable(players.get(player));
    }

    Optional<OnlineEntry> onlineEntry(UUID player) {
        return Optional.ofNullable(online.get(player));
    }

    Optional<PlayerSnapshot> snapshot(UUID player) {
        PlayerEntry entry = players.get(player);
        if (entry == null) {
            return Optional.empty();
        }
        OnlineEntry live = online.get(player);
        return Optional.of(new PlayerSnapshot(entry.record(), entry.view(), entry.loadout(), entry.owned(),
                live == null ? Optional.empty() : live.today(),
                live == null ? Optional.empty() : Optional.of(live.xpToday()),
                live == null ? 0 : live.loginStreak()));
    }

    Optional<UUID> find(String name) {
        return Optional.ofNullable(names.get(name.toLowerCase(Locale.ROOT)));
    }

    ServiceState withPlayer(PlayerEntry entry) {
        Map<UUID, PlayerEntry> next = new HashMap<>(players);
        PlayerEntry previous = next.put(entry.record().player(), entry);
        String key = entry.record().lastKnownName().toLowerCase(Locale.ROOT);
        boolean reindex = previous == null
                || !previous.record().lastKnownName().equals(entry.record().lastKnownName())
                || !entry.record().player().equals(names.get(key));
        return new ServiceState(next, online, reindex ? index(next) : names);
    }

    ServiceState withOnline(UUID player, OnlineEntry entry) {
        Map<UUID, OnlineEntry> next = new HashMap<>(online);
        next.put(player, entry);
        return new ServiceState(players, next, names);
    }

    ServiceState withoutOnline(UUID player) {
        if (!online.containsKey(player)) {
            return this;
        }
        Map<UUID, OnlineEntry> next = new HashMap<>(online);
        next.remove(player);
        return new ServiceState(players, next, names);
    }

    ServiceState rebuilt(RuleSet rules) {
        Map<UUID, PlayerEntry> next = new HashMap<>(players.size());
        players.forEach((id, e) -> next.put(id, PlayerEntry.build(e.record(), e.loadout(), e.owned(), rules)));
        return new ServiceState(next, online, names);
    }

    private static Map<String, UUID> index(Map<UUID, PlayerEntry> players) {
        Map<String, ProgressionRecord> best = new HashMap<>();
        for (PlayerEntry e : players.values()) {
            ProgressionRecord r = e.record();
            best.merge(r.lastKnownName().toLowerCase(Locale.ROOT), r,
                    (a, b) -> b.updatedAt() > a.updatedAt()
                            || (b.updatedAt() == a.updatedAt() && b.player().compareTo(a.player()) > 0) ? b : a);
        }
        Map<String, UUID> out = new HashMap<>(best.size());
        best.forEach((name, r) -> out.put(name, r.player()));
        return out;
    }
}
