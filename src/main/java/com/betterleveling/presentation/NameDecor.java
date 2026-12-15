package com.betterleveling.presentation;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.Loadout;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class NameDecor {

    record Segment(String text, List<Integer> colors) {
    }

    private NameDecor() {
    }

    /** Star, badge and title in display order. */
    static List<Segment> prefix(PlayerProgressionView view, Loadout loadout, CosmeticCatalog catalog, int starRgb) {
        List<Segment> segments = new ArrayList<>(3);
        segments.add(new Segment(view.formattedStar(), List.of(starRgb)));
        equipped(loadout, catalog, CosmeticCategory.BADGE)
                .ifPresent(def -> segments.add(new Segment(def.text(), def.colors().subList(0, 1))));
        equipped(loadout, catalog, CosmeticCategory.TITLE)
                .ifPresent(def -> segments.add(new Segment(def.text(), def.colors())));
        return segments;
    }

    static Optional<CosmeticDefinition> equipped(Loadout loadout, CosmeticCatalog catalog, CosmeticCategory category) {
        return loadout.equipped(category).flatMap(catalog::find).filter(def -> def.category() == category);
    }
}
