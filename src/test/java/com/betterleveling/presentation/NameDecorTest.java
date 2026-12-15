package com.betterleveling.presentation;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.cosmetics.ConfiguredCosmeticCatalog;
import com.betterleveling.core.config.CosmeticsConfig;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.Loadout;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameDecorTest {

    private final ConfiguredCosmeticCatalog catalog = new ConfiguredCosmeticCatalog(CosmeticsConfig.defaults());
    private final PlayerProgressionView view = new PlayerProgressionView(UUID.randomUUID(), 12, 0, 100, 1, "✦",
            Optional.empty(), Optional.empty(), List.of(), "[✦12]");

    @Test
    void showsOnlyTheStarWithoutCosmetics() {
        assertEquals(List.of(new NameDecor.Segment("[✦12]", List.of(0xFFFFFF))),
                NameDecor.prefix(view, Loadout.EMPTY, catalog, 0xFFFFFF));
    }

    @Test
    void ordersStarBadgeTitleAndKeepsGradientStops() {
        Loadout loadout = new Loadout(java.util.Map.of(
                CosmeticCategory.TITLE, "title_mythic",
                CosmeticCategory.BADGE, "badge_crown"), Set.of());

        assertEquals(List.of(
                        new NameDecor.Segment("[✦12]", List.of(0xFFFFFF)),
                        new NameDecor.Segment("♛", List.of(0xFFD700)),
                        new NameDecor.Segment("Mythic", List.of(0xFF5555, 0xFFAA00, 0xFFFF55))),
                NameDecor.prefix(view, loadout, catalog, 0xFFFFFF));
    }

    @Test
    void ignoresUnknownAndMiscategorisedIds() {
        Loadout loadout = Loadout.EMPTY
                .withEquipped(CosmeticCategory.TITLE, Optional.of("removed_title"))
                .withEquipped(CosmeticCategory.BADGE, Optional.of("title_mythic"));

        assertEquals(1, NameDecor.prefix(view, loadout, catalog, 0xFFFFFF).size());
        assertTrue(NameDecor.equipped(loadout, catalog, CosmeticCategory.BADGE).isEmpty());
    }
}
