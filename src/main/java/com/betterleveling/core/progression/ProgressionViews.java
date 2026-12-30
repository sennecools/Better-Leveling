package com.betterleveling.core.progression;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.Loadout;

import java.util.List;
import java.util.Optional;

/** The single place a PlayerProgressionView is derived; equipped ids missing from the catalog read as unequipped. */
public final class ProgressionViews {

    private ProgressionViews() {
    }

    public static PlayerProgressionView build(ProgressionRecord record, Loadout loadout, CosmeticCatalog catalog,
                                              ProgressionRules rules) {
        int level = record.level();
        int star = rules.star(level);
        Optional<CosmeticDefinition> title = equipped(loadout, catalog, CosmeticCategory.TITLE);
        Optional<CosmeticDefinition> badge = equipped(loadout, catalog, CosmeticCategory.BADGE);
        List<Integer> gradient = equipped(loadout, catalog, CosmeticCategory.NAME_GRADIENT)
                .map(CosmeticDefinition::colors)
                .orElse(List.of());
        List<Integer> plate = equipped(loadout, catalog, CosmeticCategory.NAME_PLATE)
                .map(CosmeticDefinition::colors)
                .orElse(List.of());
        return new PlayerProgressionView(
                record.player(),
                level,
                record.xp(),
                rules.xpForNextLevel(level),
                star,
                rules.starTier(star).icon(),
                title.map(CosmeticDefinition::text),
                badge.map(CosmeticDefinition::text),
                gradient,
                rules.formattedStar(level),
                plate);
    }

    private static Optional<CosmeticDefinition> equipped(Loadout loadout, CosmeticCatalog catalog,
                                                         CosmeticCategory category) {
        return loadout.equipped(category)
                .flatMap(catalog::find)
                .filter(def -> def.category() == category);
    }
}
