package com.betterleveling.daily;

import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.daily.ChallengeType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChallengeTargetsTest {

    private static final Map<String, Set<String>> ITEMS = Map.of(
            "minecraft:bread", Set.of("minecraft:bread"),
            "minecraft:oak_planks", Set.of("minecraft:oak_planks"),
            "#minecraft:planks", Set.of("minecraft:oak_planks", "minecraft:birch_planks"));
    private static final Map<ChallengeType, Map<String, Set<String>>> REGISTRY = Map.of(
            ChallengeType.CRAFT_ITEM, ITEMS,
            ChallengeType.OBTAIN_ITEM, ITEMS,
            ChallengeType.MINE_BLOCK, Map.of(
                    "minecraft:stone", Set.of("minecraft:stone"),
                    "#c:ores", Set.of("minecraft:coal_ore", "minecraft:iron_ore")),
            ChallengeType.KILL_MOB, Map.of(
                    "minecraft:zombie", Set.of("minecraft:zombie"),
                    "#minecraft:skeletons", Set.of("minecraft:skeleton", "minecraft:stray")));

    private final List<String> warnings = new ArrayList<>();
    private final ChallengeTargets targets = new ChallengeTargets(
            (type, token) -> REGISTRY.get(type).getOrDefault(token, Set.of()), warnings::add);

    private static ChallengeTemplate t(String id, ChallengeType type, String target) {
        return new ChallengeTemplate(id, type, target, 4, 7, "Do " + id, "hard", 10, 40);
    }

    private static ChallengeTargets withoutLookup() {
        return new ChallengeTargets((type, token) -> {
            throw new AssertionError("looked up " + type + " " + token);
        }, warning -> {
            throw new AssertionError(warning);
        });
    }

    @Test
    void keepsKnownIdsAndTagsOfEveryRegistryType() {
        List<ChallengeTemplate> source = new ArrayList<>();
        REGISTRY.forEach((type, tokens) -> tokens.keySet().forEach(token ->
                source.add(t("t" + source.size(), type, token))));

        assertEquals(source, targets.filter(source));
        assertEquals(List.of(), warnings);
    }

    @Test
    void skipsTemplatesWithoutAnyKnownTargetForEveryRegistryType() {
        for (ChallengeType type : REGISTRY.keySet()) {
            warnings.clear();
            assertEquals(List.of(), targets.filter(List.of(
                    t("missing_id", type, "gone:thing"),
                    t("missing_tag", type, "#gone:things"),
                    t("missing_both", type, "gone:first,#gone:second"))));
            assertEquals(List.of(
                    "Ignoring unknown " + type + " target gone:thing in daily challenge missing_id",
                    "Ignoring unknown " + type + " target #gone:things in daily challenge missing_tag",
                    "Ignoring unknown " + type + " target gone:first in daily challenge missing_both",
                    "Ignoring unknown " + type + " target #gone:second in daily challenge missing_both"), warnings);
        }
    }

    @Test
    void looksUpTokensInTheRegistryOfTheirType() {
        ChallengeTemplate kill = t("kill", ChallengeType.KILL_MOB, "minecraft:zombie");

        assertEquals(List.of(kill), targets.filter(List.of(
                t("mine", ChallengeType.MINE_BLOCK, "minecraft:zombie"), kill)));
        assertEquals(List.of("Ignoring unknown MINE_BLOCK target minecraft:zombie in daily challenge mine"), warnings);
    }

    @Test
    void narrowsMixedListsAndKeepsTheOtherFields() {
        assertEquals(List.of(t("mixed", ChallengeType.MINE_BLOCK, "minecraft:stone,#c:ores")),
                targets.filter(List.of(t("mixed", ChallengeType.MINE_BLOCK,
                        "gone:rock,minecraft:stone,#gone:ores,#c:ores"))));
        assertEquals(2, warnings.size());
    }

    @Test
    void warnsOncePerTypeAndTokenNamingEveryTemplate() {
        targets.filter(List.of(
                t("a", ChallengeType.CRAFT_ITEM, "gone:thing,minecraft:bread,gone:thing"),
                t("b", ChallengeType.CRAFT_ITEM, "gone:thing"),
                t("c", ChallengeType.OBTAIN_ITEM, "gone:thing")));

        assertEquals(List.of(
                "Ignoring unknown CRAFT_ITEM target gone:thing in daily challenge a, b",
                "Ignoring unknown OBTAIN_ITEM target gone:thing in daily challenge c"), warnings);
    }

    @Test
    void wildcardsAndOtherTypesNeverUseTheLookup() {
        List<ChallengeTemplate> source = List.of(
                t("craft", ChallengeType.CRAFT_ITEM, "*"),
                t("obtain", ChallengeType.OBTAIN_ITEM, "*"),
                t("mine", ChallengeType.MINE_BLOCK, "*"),
                t("kill", ChallengeType.KILL_MOB, "*"),
                t("active", ChallengeType.ACTIVE_TIME, "*"),
                t("catch", ChallengeType.CATCH_POKEMON, "cobblemon:pikachu"),
                t("type", ChallengeType.CATCH_TYPE, "fire"));

        ChallengeTargets offline = withoutLookup();
        assertEquals(source, offline.filter(source));
        assertTrue(offline.matches(ChallengeType.MINE_BLOCK, "*", "minecraft:stone"));
        assertTrue(offline.matches(ChallengeType.CATCH_POKEMON, "*", "cobblemon:eevee"));
        assertTrue(offline.matches(ChallengeType.CATCH_POKEMON, "cobblemon:pikachu", "cobblemon:pikachu"));
        assertFalse(offline.matches(ChallengeType.CATCH_POKEMON, "cobblemon:pikachu", "cobblemon:eevee"));
    }

    @Test
    void matchesIdsAndTagMembersOfEveryRegistryType() {
        REGISTRY.forEach((type, tokens) -> tokens.forEach((token, ids) -> {
            ids.forEach(id -> assertTrue(targets.matches(type, token, id), type + " " + token + " " + id));
            assertFalse(targets.matches(type, token, "minecraft:other"), type + " " + token);
        }));
        assertFalse(targets.matches(ChallengeType.MINE_BLOCK, "minecraft:stone", "minecraft:stone_bricks"));
    }

    @Test
    void savedTargetsMatchBeforeAndAfterFiltering() {
        String original = "gone:mob,minecraft:zombie,#gone:mobs,#minecraft:skeletons";
        String filtered = targets.filter(List.of(t("kill", ChallengeType.KILL_MOB, original))).getFirst().target();
        assertEquals("minecraft:zombie,#minecraft:skeletons", filtered);

        for (String saved : List.of(original, filtered)) {
            assertTrue(targets.matches(ChallengeType.KILL_MOB, saved, "minecraft:zombie"));
            assertTrue(targets.matches(ChallengeType.KILL_MOB, saved, "minecraft:stray"));
            assertFalse(targets.matches(ChallengeType.KILL_MOB, saved, "gone:mob"));
            assertFalse(targets.matches(ChallengeType.KILL_MOB, saved, "minecraft:creeper"));
        }
        assertFalse(targets.matches(ChallengeType.KILL_MOB, "gone:mob", "minecraft:zombie"));
    }
}
