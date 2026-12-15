package com.betterleveling.storage;

import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.storage.CosmeticRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class SqliteCosmeticRepository implements CosmeticRepository {

    private record Owned(UUID player, OwnedCosmetic cosmetic) {
    }

    private record Equipped(UUID player, CosmeticCategory category, String cosmeticId) {
    }

    private record Disabled(UUID player, CosmeticToggle toggle) {
    }

    private final SqliteTx tx;

    SqliteCosmeticRepository(SqliteTx tx) {
        this.tx = tx;
    }

    @Override
    public List<OwnedCosmetic> owned(UUID player) {
        Objects.requireNonNull(player, "player");
        return List.copyOf(tx.sql().list("SELECT cosmetic_id, source, acquired_at FROM cosmetics_owned "
                        + "WHERE player_uuid = ? ORDER BY acquired_at, cosmetic_id",
                SqliteCosmeticRepository::mapOwned, player));
    }

    @Override
    public Map<UUID, List<OwnedCosmetic>> allOwned() {
        Map<UUID, List<OwnedCosmetic>> out = new LinkedHashMap<>();
        tx.sql().list("SELECT player_uuid, cosmetic_id, source, acquired_at FROM cosmetics_owned "
                                + "ORDER BY player_uuid, acquired_at, cosmetic_id",
                        row -> new Owned(Sql.uuid(row, "player_uuid"), mapOwned(row)))
                .forEach(o -> out.computeIfAbsent(o.player(), p -> new ArrayList<>()).add(o.cosmetic()));
        out.replaceAll((player, list) -> List.copyOf(list));
        return Collections.unmodifiableMap(out);
    }

    @Override
    public boolean grant(UUID player, OwnedCosmetic cosmetic) {
        Objects.requireNonNull(player, "player");
        return tx.sql().update("INSERT INTO cosmetics_owned (player_uuid, cosmetic_id, source, acquired_at) "
                        + "VALUES (?, ?, ?, ?) ON CONFLICT (player_uuid, cosmetic_id) DO NOTHING",
                player, cosmetic.cosmeticId(), cosmetic.source(), cosmetic.acquiredAt()) == 1;
    }

    @Override
    public boolean revoke(UUID player, String cosmeticId) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(cosmeticId, "cosmeticId");
        return tx.sql().update("DELETE FROM cosmetics_owned WHERE player_uuid = ? AND cosmetic_id = ?",
                player, cosmeticId) > 0;
    }

    @Override
    public Loadout loadout(UUID player) {
        Objects.requireNonNull(player, "player");
        Map<CosmeticCategory, String> equipped = new EnumMap<>(CosmeticCategory.class);
        tx.sql().list("SELECT category, cosmetic_id FROM cosmetics_loadout WHERE player_uuid = ?",
                        row -> Map.entry(Sql.enumValue(row, "category", CosmeticCategory.class),
                                row.getString("cosmetic_id")), player)
                .forEach(e -> equipped.put(e.getKey(), e.getValue()));
        Set<CosmeticToggle> disabled = EnumSet.noneOf(CosmeticToggle.class);
        disabled.addAll(tx.sql().list("SELECT toggle FROM cosmetic_toggles WHERE player_uuid = ?",
                row -> Sql.enumValue(row, "toggle", CosmeticToggle.class), player));
        return new Loadout(equipped, disabled);
    }

    @Override
    public Map<UUID, Loadout> allLoadouts() {
        Map<UUID, Map<CosmeticCategory, String>> equipped = new LinkedHashMap<>();
        Map<UUID, Set<CosmeticToggle>> disabled = new LinkedHashMap<>();
        tx.sql().list("SELECT player_uuid, category, cosmetic_id FROM cosmetics_loadout ORDER BY player_uuid",
                        row -> new Equipped(Sql.uuid(row, "player_uuid"),
                                Sql.enumValue(row, "category", CosmeticCategory.class), row.getString("cosmetic_id")))
                .forEach(e -> equipped.computeIfAbsent(e.player(), p -> new EnumMap<>(CosmeticCategory.class))
                        .put(e.category(), e.cosmeticId()));
        tx.sql().list("SELECT player_uuid, toggle FROM cosmetic_toggles ORDER BY player_uuid",
                        row -> new Disabled(Sql.uuid(row, "player_uuid"),
                                Sql.enumValue(row, "toggle", CosmeticToggle.class)))
                .forEach(d -> disabled.computeIfAbsent(d.player(), p -> EnumSet.noneOf(CosmeticToggle.class))
                        .add(d.toggle()));
        Map<UUID, Loadout> out = new LinkedHashMap<>();
        equipped.forEach((player, map) -> out.put(player, new Loadout(map, disabled.getOrDefault(player, Set.of()))));
        disabled.forEach((player, set) -> out.putIfAbsent(player, new Loadout(Map.of(), set)));
        return Collections.unmodifiableMap(out);
    }

    @Override
    public void saveLoadout(UUID player, Loadout loadout) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(loadout, "loadout");
        Sql sql = tx.sql();
        sql.update("DELETE FROM cosmetics_loadout WHERE player_uuid = ?", player);
        sql.update("DELETE FROM cosmetic_toggles WHERE player_uuid = ?", player);
        for (Map.Entry<CosmeticCategory, String> e : loadout.equipped().entrySet()) {
            sql.update("INSERT INTO cosmetics_loadout (player_uuid, category, cosmetic_id) VALUES (?, ?, ?)",
                    player, e.getKey(), e.getValue());
        }
        for (CosmeticToggle toggle : loadout.disabledToggles()) {
            sql.update("INSERT INTO cosmetic_toggles (player_uuid, toggle) VALUES (?, ?)", player, toggle);
        }
    }

    private static OwnedCosmetic mapOwned(ResultSet row) throws SQLException {
        return new OwnedCosmetic(row.getString("cosmetic_id"), Sql.enumValue(row, "source", CosmeticSource.class),
                row.getLong("acquired_at"));
    }
}
