package com.betterleveling.presentation;

import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoticePreferencesTest {

    /** Follows the rules of the Better-UI store for one player. */
    public static final class Store {
        static final Map<String, Boolean> CHOSEN = new HashMap<>();
        static final Set<String> EXCEPTIONS = new HashSet<>();
        static boolean quiet;

        public static boolean wants(ServerPlayer player, String kind, boolean fallback) {
            return quiet ? EXCEPTIONS.contains(kind) : CHOSEN.getOrDefault(kind, fallback);
        }

        public static void set(ServerPlayer player, String kind, boolean on) {
            if (!quiet) {
                CHOSEN.put(kind, on);
            } else if (on) {
                EXCEPTIONS.add(kind);
            } else {
                EXCEPTIONS.remove(kind);
            }
        }

        static void quiet(boolean on) {
            quiet = on;
            EXCEPTIONS.clear();
        }
    }

    public static final class Broken {
        public static boolean wants(ServerPlayer player, String kind, boolean fallback) {
            throw new IllegalStateException("broken");
        }

        public static void set(ServerPlayer player, String kind, boolean on) {
            throw new IllegalStateException("broken");
        }
    }

    private static final Loadout EFFECTS_OFF = Loadout.EMPTY.withToggle(CosmeticToggle.LEVEL_UP_EFFECTS, false);

    private final NoticePreferences stored = new NoticePreferences(Store.class.getName());
    private final NoticePreferences absent = new NoticePreferences("com.betterleveling.Missing");

    @BeforeEach
    void reset() {
        Store.CHOSEN.clear();
        Store.quiet(false);
    }

    @Test
    void everythingIsOnByDefault() {
        Map<String, Boolean> expected = Map.of("level.popup", true, "level.effects", true, "level.gains", true,
                "level.unlocks", true, "level.player_messages", true, "challenge.done", true, "challenge.bar", true);

        assertEquals(expected, stored.states(null, Loadout.EMPTY));
        assertEquals(expected, absent.states(null, Loadout.EMPTY));
    }

    @Test
    void savedSwitchesDecideWithoutTheStore() {
        for (CosmeticToggle toggle : CosmeticToggle.values()) {
            assertFalse(absent.keeps(toggle));
            assertTrue(absent.enabled(null, Loadout.EMPTY, toggle));
            assertFalse(absent.enabled(null, Loadout.EMPTY.withToggle(toggle, false), toggle));
        }
    }

    @Test
    void savedSwitchCountsUntilThePlayerChooses() {
        assertFalse(stored.wants(null, EFFECTS_OFF, "level.popup"));
        assertFalse(stored.wants(null, EFFECTS_OFF, "level.effects"));
        assertTrue(stored.wants(null, EFFECTS_OFF, "level.unlocks"));

        stored.set(null, CosmeticToggle.LEVEL_UP_EFFECTS, true);

        assertTrue(stored.wants(null, EFFECTS_OFF, "level.popup"));
        assertTrue(stored.wants(null, EFFECTS_OFF, "level.effects"));
    }

    @Test
    void levelUpSwitchIsOnWhileOneOfItsKindsIs() {
        Store.set(null, "level.popup", false);
        assertTrue(stored.enabled(null, Loadout.EMPTY, CosmeticToggle.LEVEL_UP_EFFECTS));

        stored.set(null, CosmeticToggle.LEVEL_UP_EFFECTS, false);

        assertEquals(Map.of("level.popup", false, "level.effects", false), Store.CHOSEN);
        assertFalse(stored.enabled(null, Loadout.EMPTY, CosmeticToggle.LEVEL_UP_EFFECTS));
    }

    @Test
    void quietModeGivesTheSavedSwitchesBack() {
        Store.quiet(true);
        assertFalse(stored.enabled(null, Loadout.EMPTY, CosmeticToggle.CHALLENGE_BOSSBAR));
        stored.set(null, CosmeticToggle.LEVEL_UP_EFFECTS, true);
        assertTrue(stored.enabled(null, EFFECTS_OFF, CosmeticToggle.LEVEL_UP_EFFECTS));

        Store.quiet(false);

        assertFalse(stored.enabled(null, EFFECTS_OFF, CosmeticToggle.LEVEL_UP_EFFECTS));
        assertTrue(stored.enabled(null, EFFECTS_OFF, CosmeticToggle.CHALLENGE_BOSSBAR));
    }

    @Test
    void trailsStayInTheLoadout() {
        Store.quiet(true);

        assertFalse(stored.keeps(CosmeticToggle.SEE_OTHER_TRAILS));
        assertTrue(stored.enabled(null, Loadout.EMPTY, CosmeticToggle.SEE_OTHER_TRAILS));
    }

    @Test
    void withoutTheStoreOnlyTheOwnSwitchHidesAFirework() {
        assertTrue(absent.sharesFirework(null, Loadout.EMPTY));
        assertFalse(absent.sharesFirework(null, EFFECTS_OFF));
        assertTrue(absent.seesFireworks(null, EFFECTS_OFF));
    }

    @Test
    void withTheStoreEachViewerDecidesAboutFireworks() {
        assertFalse(stored.sharesFirework(null, EFFECTS_OFF));
        assertFalse(stored.seesFireworks(null, EFFECTS_OFF));

        Store.set(null, "level.effects", false);
        assertTrue(stored.sharesFirework(null, Loadout.EMPTY));
        assertFalse(stored.seesFireworks(null, Loadout.EMPTY));

        Store.set(null, "level.effects", true);
        assertTrue(stored.sharesFirework(null, EFFECTS_OFF));
        assertTrue(stored.seesFireworks(null, EFFECTS_OFF));
    }

    @Test
    void failingStoreKeepsTheSavedSwitchAndReportsTheClick() {
        NoticePreferences broken = new NoticePreferences(Broken.class.getName());

        assertTrue(broken.wants(null, Loadout.EMPTY, "level.popup"));
        assertFalse(broken.wants(null, EFFECTS_OFF, "level.popup"));
        assertThrows(IllegalStateException.class, () -> broken.set(null, CosmeticToggle.XP_ACTIONBAR, false));
    }
}
