package com.betterleveling.core.cosmetic;

import com.betterleveling.core.Checks;

import java.util.Objects;

public record OwnedCosmetic(String cosmeticId, CosmeticSource source, long acquiredAt) {

    public OwnedCosmetic {
        Checks.id(cosmeticId, "cosmeticId");
        Objects.requireNonNull(source, "source");
    }
}
