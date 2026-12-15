package com.betterleveling.ui;

import com.betterleveling.core.cosmetic.PurchaseEligibility;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CosmeticStateTest {

    @Test
    void derivesTheWardrobeState() {
        assertEquals(CosmeticState.EQUIPPED, CosmeticState.of(true, PurchaseEligibility.ALREADY_OWNED, false));
        assertEquals(CosmeticState.OWNED, CosmeticState.of(false, PurchaseEligibility.ALREADY_OWNED, false));
        assertEquals(CosmeticState.PURCHASABLE, CosmeticState.of(false, PurchaseEligibility.OK, true));
        assertEquals(CosmeticState.ECONOMY_UNAVAILABLE, CosmeticState.of(false, PurchaseEligibility.OK, false));
        assertEquals(CosmeticState.LEVEL_LOCKED, CosmeticState.of(false, PurchaseEligibility.LEVEL_TOO_LOW, true));
        assertEquals(CosmeticState.NOT_FOR_SALE, CosmeticState.of(false, PurchaseEligibility.NOT_FOR_SALE, true));
    }
}
