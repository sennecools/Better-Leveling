package com.betterleveling.cosmetics;

import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.core.config.ProgressionConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.PurchaseEligibility;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguredCosmeticCatalogTest {

    private static final CosmeticDefinition FREE = title("free", 0, 1);
    private static final CosmeticDefinition BADGE = new CosmeticDefinition("badge", CosmeticCategory.BADGE, "Badge",
            10, 1, "*", List.of(0xFFFFFF), "");
    private static final CosmeticDefinition PAID = title("paid", 100, 10);

    private static final ConfiguredCosmeticCatalog DEFAULTS =
            new ConfiguredCosmeticCatalog(CosmeticsConfig.defaults());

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

    @Test
    void offersAWideDefaultChoiceInEveryCategory() {
        Map<CosmeticCategory, Integer> minimum = Map.of(
                CosmeticCategory.TITLE, 20,
                CosmeticCategory.BADGE, 14,
                CosmeticCategory.NAME_GRADIENT, 14,
                CosmeticCategory.TRAIL, 14,
                CosmeticCategory.JOIN_MESSAGE, 14,
                CosmeticCategory.LEAVE_MESSAGE, 14,
                CosmeticCategory.DEATH_MESSAGE, 12,
                CosmeticCategory.LEVEL_UP_EFFECT, 8,
                CosmeticCategory.CHAT_COLOR, 5,
                CosmeticCategory.NAME_PLATE, 5);
        for (CosmeticCategory category : CosmeticCategory.values()) {
            int size = DEFAULTS.byCategory(category).size();
            assertTrue(size >= minimum.get(category), category + " has only " + size);
        }
    }

    @Test
    void chatColorsAndNamePlatesCheckTheirColorCount() {
        assertThrows(IllegalArgumentException.class, () -> new CosmeticDefinition("chat", CosmeticCategory.CHAT_COLOR,
                "Chat", 0, 1, "", List.of(1, 2, 3), ""));
        assertThrows(IllegalArgumentException.class, () -> new CosmeticDefinition("plate", CosmeticCategory.NAME_PLATE,
                "Plate", 0, 1, "", List.of(1), ""));
    }

    @Test
    void keepsEveryPreviouslyReleasedDefaultId() {
        List<String> released = List.of("title_novice", "title_adventurer", "title_veteran", "title_champion",
                "title_legend", "title_mythic", "title_wanderer", "title_builder", "title_tamer", "badge_spark",
                "badge_crown", "badge_mythic", "badge_heart", "badge_sword", "gradient_sunset", "gradient_ocean",
                "gradient_aurora", "gradient_royal", "gradient_ember", "gradient_mint", "trail_happy", "trail_flame",
                "trail_end_rod", "trail_heart", "trail_cherry", "trail_soul", "join_herald", "join_storm",
                "leave_wave", "death_dramatic", "effect_classic", "effect_celebration", "effect_mythic");
        assertEquals(List.of(), released.stream().filter(id -> DEFAULTS.find(id).isEmpty()).toList());
    }

    @Test
    void everyDefaultIsEitherSoldOrAMilestoneReward() {
        Set<String> rewards = ProgressionConfig.defaults().milestones().stream()
                .flatMap(milestone -> milestone.cosmeticIds().stream())
                .collect(Collectors.toSet());
        for (CosmeticDefinition def : DEFAULTS.all()) {
            assertEquals(rewards.contains(def.id()) || def.unlockedByLevel(), !def.forSale(), def.id());
        }
    }

    @Test
    void everyMilestoneUnlocksACosmetic() {
        assertTrue(ProgressionConfig.defaults().milestones().stream()
                .noneMatch(milestone -> milestone.cosmeticIds().isEmpty()));
    }

    @Test
    void defaultShopStartsAffordableAndGatesRiseWithPrice() {
        for (CosmeticCategory category : CosmeticCategory.values()) {
            List<CosmeticDefinition> shop = DEFAULTS.byCategory(category).stream()
                    .filter(CosmeticDefinition::forSale)
                    .sorted(Comparator.comparingLong(CosmeticDefinition::price))
                    .toList();
            if (shop.isEmpty()) {
                continue;
            }
            assertEquals(1, shop.getFirst().requiredLevel(), category.name());
            assertTrue(shop.getFirst().price() <= 25_000, category.name());
            for (int i = 1; i < shop.size(); i++) {
                assertTrue(shop.get(i).requiredLevel() >= shop.get(i - 1).requiredLevel(), shop.get(i).id());
            }
        }
    }

    @Test
    void defaultNamesAndTextsAreDistinctPerCategory() {
        for (CosmeticCategory category : CosmeticCategory.values()) {
            List<CosmeticDefinition> defs = DEFAULTS.byCategory(category);
            assertEquals(defs.size(), defs.stream().map(CosmeticDefinition::displayName).distinct().count());
            assertEquals(defs.size(), defs.stream()
                    .map(def -> def.text() + def.colors() + def.resourceId()).distinct().count());
        }
    }
}
