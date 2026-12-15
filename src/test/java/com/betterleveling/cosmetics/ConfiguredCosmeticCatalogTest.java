package com.betterleveling.cosmetics;

import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.PurchaseEligibility;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguredCosmeticCatalogTest {

    private static final CosmeticDefinition FREE = title("free", 0, 1);
    private static final CosmeticDefinition BADGE = new CosmeticDefinition("badge", CosmeticCategory.BADGE, "Badge",
            10, 1, "*", List.of(0xFFFFFF), "");
    private static final CosmeticDefinition PAID = title("paid", 100, 10);

    private final ConfiguredCosmeticCatalog catalog =
            new ConfiguredCosmeticCatalog(new CosmeticsConfig(List.of(FREE, BADGE, PAID)));

    private static CosmeticDefinition title(String id, long price, int requiredLevel) {
        return new CosmeticDefinition(id, CosmeticCategory.TITLE, id, price, requiredLevel, id, List.of(0xFFFFFF), "");
    }

    @Test
    void keepsConfigOrder() {
        assertEquals(List.of(FREE, BADGE, PAID), catalog.all());
        assertEquals(List.of(FREE, PAID), catalog.byCategory(CosmeticCategory.TITLE));
        assertEquals(List.of(), catalog.byCategory(CosmeticCategory.TRAIL));
        assertEquals(PAID, catalog.find("paid").orElseThrow());
        assertTrue(catalog.find("missing").isEmpty());
    }

    @Test
    void checksEligibilityInContractOrder() {
        assertEquals(PurchaseEligibility.UNKNOWN, catalog.purchaseEligibility("missing", 1, Set.of("missing")));
        assertEquals(PurchaseEligibility.ALREADY_OWNED, catalog.purchaseEligibility("free", 1, Set.of("free")));
        assertEquals(PurchaseEligibility.NOT_FOR_SALE, catalog.purchaseEligibility("free", 1, Set.of()));
        assertEquals(PurchaseEligibility.LEVEL_TOO_LOW, catalog.purchaseEligibility("paid", 9, Set.of()));
        assertEquals(PurchaseEligibility.OK, catalog.purchaseEligibility("paid", 10, Set.of()));
    }

    @Test
    void equipsOnlyOwnedEntriesOfTheRightCategory() {
        assertTrue(catalog.canEquip("free", CosmeticCategory.TITLE, Set.of("free")));
        assertFalse(catalog.canEquip("free", CosmeticCategory.BADGE, Set.of("free")));
        assertFalse(catalog.canEquip("free", CosmeticCategory.TITLE, Set.of()));
        assertFalse(catalog.canEquip("missing", CosmeticCategory.TITLE, Set.of("missing")));
    }

    @Test
    void buildsTheDefaultCatalog() {
        CosmeticsConfig defaults = CosmeticsConfig.defaults();
        assertEquals(defaults.catalog(), new ConfiguredCosmeticCatalog(defaults).all());
    }
}
