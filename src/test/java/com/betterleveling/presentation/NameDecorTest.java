package com.betterleveling.presentation;

import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.Loadout;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameDecorTest {

    private final ConfiguredCosmeticCatalog catalog = new ConfiguredCosmeticCatalog(CosmeticsConfig.defaults());

    @Test
    void showsNothingWithoutCosmetics() {
        assertTrue(NameDecor.prefix(Loadout.EMPTY, catalog).isEmpty());
    }

    @Test
    void ordersBadgeTitleAndKeepsGradientStops() {
        Loadout loadout = new Loadout(java.util.Map.of(
                CosmeticCategory.TITLE, "title_mythic",
                CosmeticCategory.BADGE, "badge_crown"), Set.of());

        assertEquals(List.of(
                        new NameDecor.Segment("♛", List.of(0xFFD700)),
                        new NameDecor.Segment("Mythic", List.of(0xFF5555, 0xFFAA00, 0xFFFF55))),
                NameDecor.prefix(loadout, catalog));
    }

    @Test
    void ignoresUnknownAndMiscategorisedIds() {
        Loadout loadout = Loadout.EMPTY
                .withEquipped(CosmeticCategory.TITLE, Optional.of("removed_title"))
                .withEquipped(CosmeticCategory.BADGE, Optional.of("title_mythic"));

        assertTrue(NameDecor.prefix(loadout, catalog).isEmpty());
        assertTrue(NameDecor.equipped(loadout, catalog, CosmeticCategory.BADGE).isEmpty());
    }
}
