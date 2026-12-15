package com.betterleveling.core.service;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.perk.PerkReport;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Facade for UI, commands and runtime; reads any thread, actions main thread, futures main thread. CONTRACTS.md 12. */
public interface LevelingService {

    Optional<PlayerSnapshot> snapshot(UUID player);

    Optional<PlayerProgressionView> view(UUID player);

    /** Case-insensitive last known name; most recently updated wins on duplicates. */
    Optional<UUID> findPlayer(String name);

    CompletableFuture<ActionResult> purchaseCosmetic(UUID player, String cosmeticId);

    CompletableFuture<ActionResult> equip(UUID player, String cosmeticId);

    CompletableFuture<ActionResult> unequip(UUID player, CosmeticCategory category);

    CompletableFuture<ActionResult> setToggle(UUID player, CosmeticToggle toggle, boolean enabled);

    CompletableFuture<ActionResult> rerollDaily(UUID player, int slot);

    CompletableFuture<ActionResult> purchaseBonusChallenge(UUID player);

    CompletableFuture<ActionResult> adminAddXp(UUID player, long xp);

    CompletableFuture<ActionResult> adminSetLevel(UUID player, int level);

    CompletableFuture<ActionResult> adminGrantCosmetic(UUID player, String cosmeticId);

    CompletableFuture<ActionResult> adminResetDailies(UUID player);

    CompletableFuture<PerkReport> auditPerks(UUID player);

    CompletableFuture<PerkReport> reconcilePerks(UUID player);
}
