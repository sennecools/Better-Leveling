package com.betterleveling.core.progression;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.StarTier;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.PurchaseEligibility;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.perk.PerkTargets;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressionViewsTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final List<CosmeticDefinition> DEFS = List.of(
            new CosmeticDefinition("title_a", CosmeticCategory.TITLE, "A", 0, 1, "Hero", List.of(0xFFFFFF), ""),
            new CosmeticDefinition("badge_a", CosmeticCategory.BADGE, "B", 0, 1, "✦", List.of(0xFFFFFF), ""),
            new CosmeticDefinition("grad_a", CosmeticCategory.NAME_GRADIENT, "G", 0, 1, "", List.of(1, 2), ""),
            new CosmeticDefinition("plate_a", CosmeticCategory.NAME_PLATE, "P", 0, 1, "", List.of(3, 4), ""));

    private static final CosmeticCatalog CATALOG = new CosmeticCatalog() {
        public List<CosmeticDefinition> all() {
            return DEFS;
        }

        public Optional<CosmeticDefinition> find(String id) {
            return DEFS.stream().filter(d -> d.id().equals(id)).findFirst();
        }

        public List<CosmeticDefinition> byCategory(CosmeticCategory c) {
            return DEFS.stream().filter(d -> d.category() == c).toList();
        }

        public PurchaseEligibility purchaseEligibility(String id, int level, Set<String> owned) {
            return PurchaseEligibility.UNKNOWN;
        }

        public boolean canEquip(String id, CosmeticCategory c, Set<String> owned) {
            return false;
        }
    };

    private static final ProgressionRules RULES = new ProgressionRules() {
        public int maxLevel() {
            return 100;
        }

        public long xpForNextLevel(int level) {
            return 100;
        }

        public int star(int level) {
            return level / 10;
        }

        public StarTier starTier(int star) {
            return new StarTier(star, "★", 0xFFFFFF);
        }

        public String formattedStar(int level) {
            return "[★" + level + "]";
        }

        public Optional<XpClaim> claimFor(GameplayEvent event) {
            return Optional.empty();
        }

        public XpDecision decide(XpClaim claim, int currentLevel, DailyXpTotals today) {
            return new XpDecision(claim, claim.amount(), XpDecision.Limit.NONE);
        }

        public LevelProgress addXp(int level, long xp, long granted) {
            return new LevelProgress(level, xp + granted);
        }

        public PerkTargets perkTargets(int level) {
            return PerkTargets.NONE;
        }

        public List<LevelMilestone> milestonesBetween(int fromExclusive, int toInclusive) {
            return List.of();
        }
    };

    @Test
    void buildsViewFromEquippedCosmetics() {
        Loadout loadout = Loadout.EMPTY
                .withEquipped(CosmeticCategory.TITLE, Optional.of("title_a"))
                .withEquipped(CosmeticCategory.BADGE, Optional.of("missing"))
                .withEquipped(CosmeticCategory.NAME_GRADIENT, Optional.of("grad_a"))
                .withEquipped(CosmeticCategory.NAME_PLATE, Optional.of("plate_a"));
        PlayerProgressionView view = ProgressionViews.build(
                new ProgressionRecord(P, "Alice", 12, 30, 1000, 0, 0), loadout, CATALOG, RULES);
        assertEquals(new PlayerProgressionView(P, 12, 30, 100, 1, "★", Optional.of("Hero"), Optional.empty(),
                List.of(1, 2), "[★12]", List.of(3, 4)), view);
    }

    @Test
    void plateIsEmptyWithoutAKnownNamePlate() {
        for (Loadout loadout : List.of(Loadout.EMPTY,
                Loadout.EMPTY.withEquipped(CosmeticCategory.NAME_PLATE, Optional.of("missing")),
                Loadout.EMPTY.withEquipped(CosmeticCategory.NAME_PLATE, Optional.of("grad_a")))) {
            assertEquals(List.of(), ProgressionViews.build(
                    new ProgressionRecord(P, "Alice", 12, 30, 1000, 0, 0), loadout, CATALOG, RULES).namePlateRgb());
        }
    }
}
