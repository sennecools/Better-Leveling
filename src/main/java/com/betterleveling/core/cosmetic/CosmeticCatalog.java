package com.betterleveling.core.cosmetic;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Pure, immutable, thread-safe. Implemented by cosmetics.ConfiguredCosmeticCatalog. CONTRACTS.md section 7. */
public interface CosmeticCatalog {

    /** Config order. */
    List<CosmeticDefinition> all();

    Optional<CosmeticDefinition> find(String cosmeticId);

    /** Config order. */
    List<CosmeticDefinition> byCategory(CosmeticCategory category);

    /** Checked in order: UNKNOWN, ALREADY_OWNED, NOT_FOR_SALE, LEVEL_TOO_LOW, OK. */
    PurchaseEligibility purchaseEligibility(String cosmeticId, int level, Set<String> ownedIds);

    /** True when the id exists, its category matches and it is owned. */
    boolean canEquip(String cosmeticId, CosmeticCategory category, Set<String> ownedIds);
}
