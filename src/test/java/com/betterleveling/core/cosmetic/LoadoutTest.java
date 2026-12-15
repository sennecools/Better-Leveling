package com.betterleveling.core.cosmetic;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadoutTest {

    @Test
    void equipUnequipAndToggles() {
        Loadout l = Loadout.EMPTY.withEquipped(CosmeticCategory.TRAIL, Optional.of("trail_flame"));
        assertEquals(Optional.of("trail_flame"), l.equipped(CosmeticCategory.TRAIL));
        assertEquals(Loadout.EMPTY, l.withEquipped(CosmeticCategory.TRAIL, Optional.empty()));
        assertTrue(l.enabled(CosmeticToggle.XP_ACTIONBAR));
        Loadout off = l.withToggle(CosmeticToggle.XP_ACTIONBAR, false);
        assertFalse(off.enabled(CosmeticToggle.XP_ACTIONBAR));
        assertEquals(l, off.withToggle(CosmeticToggle.XP_ACTIONBAR, true));
    }
}
