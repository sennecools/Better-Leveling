package com.betterleveling.cosmetics;

import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.PurchaseEligibility;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class ConfiguredCosmeticCatalog implements CosmeticCatalog {

    private final List<CosmeticDefinition> all;
    private final Map<String, CosmeticDefinition> byId;

    public ConfiguredCosmeticCatalog(CosmeticsConfig config) {
        all = config.catalog();
        byId = all.stream().collect(Collectors.toUnmodifiableMap(CosmeticDefinition::id, Function.identity()));
    }

    @Override
    public List<CosmeticDefinition> all() {
        return all;
    }

    @Override
    public Optional<CosmeticDefinition> find(String cosmeticId) {
        return Optional.ofNullable(byId.get(cosmeticId));
    }

    @Override
    public List<CosmeticDefinition> byCategory(CosmeticCategory category) {
        return all.stream().filter(def -> def.category() == category).toList();
    }

    @Override
    public PurchaseEligibility purchaseEligibility(String cosmeticId, int level, Set<String> ownedIds) {
        CosmeticDefinition def = byId.get(cosmeticId);
        if (def == null) {
            return PurchaseEligibility.UNKNOWN;
        }
        if (ownedIds.contains(cosmeticId)) {
            return PurchaseEligibility.ALREADY_OWNED;
        }
        if (!def.forSale()) {
            return PurchaseEligibility.NOT_FOR_SALE;
        }
        return level < def.requiredLevel() ? PurchaseEligibility.LEVEL_TOO_LOW : PurchaseEligibility.OK;
    }

    @Override
    public boolean canEquip(String cosmeticId, CosmeticCategory category, Set<String> ownedIds) {
        return find(cosmeticId).filter(def -> def.category() == category).isPresent() && ownedIds.contains(cosmeticId);
    }
}
