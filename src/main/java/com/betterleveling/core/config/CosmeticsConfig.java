package com.betterleveling.core.config;

import com.betterleveling.core.Checks;
import com.betterleveling.core.cosmetic.CosmeticDefinition;

import java.util.List;

public record CosmeticsConfig(List<CosmeticDefinition> catalog) {

    public CosmeticsConfig {
        catalog = List.copyOf(catalog);
        Checks.unique(catalog.stream().map(CosmeticDefinition::id).toList(), "cosmetic ids");
    }

    public static CosmeticsConfig defaults() {
        return new CosmeticsConfig(DefaultContent.catalog());
    }
}
