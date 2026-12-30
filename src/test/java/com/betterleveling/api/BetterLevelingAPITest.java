package com.betterleveling.api;

import com.betterleveling.api.internal.ApiInstaller;
import com.betterleveling.api.internal.ProgressionViewSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BetterLevelingAPITest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void delegatesToInstalledSourceOnly() {
        PlayerProgressionView view = new PlayerProgressionView(P, 3, 10, 136, 0, "✧", Optional.empty(),
                Optional.empty(), List.of(), "[✧3]");
        ProgressionViewSource source = id -> id.equals(P) ? Optional.of(view) : Optional.empty();
        assertFalse(BetterLevelingAPI.isAvailable());
        assertEquals(Optional.empty(), BetterLevelingAPI.getProgressionView(P));
        ApiInstaller.install(source);
        try {
            assertThrows(IllegalStateException.class, () -> ApiInstaller.install(id -> Optional.empty()));
            assertTrue(BetterLevelingAPI.isAvailable());
            assertEquals(Optional.of(view), BetterLevelingAPI.getProgressionView(P));
            assertEquals(Optional.empty(), BetterLevelingAPI.getProgressionView(UUID.randomUUID()));
        } finally {
            assertTrue(ApiInstaller.uninstall(source));
        }
        assertFalse(BetterLevelingAPI.isAvailable());
    }

    @Test
    void viewIsImmutable() {
        java.util.ArrayList<Integer> rgb = new java.util.ArrayList<>(List.of(1, 2));
        PlayerProgressionView view = new PlayerProgressionView(P, 1, 0, 112, 0, "✧", Optional.empty(),
                Optional.empty(), rgb, "[✧1]");
        rgb.add(3);
        assertEquals(List.of(1, 2), view.nameGradientRgb());
        assertThrows(UnsupportedOperationException.class, () -> view.nameGradientRgb().add(4));
        assertThrows(IllegalArgumentException.class, () -> new PlayerProgressionView(P, 0, 0, 0, 0, "✧",
                Optional.empty(), Optional.empty(), List.of(), "[✧0]"));
    }

    @Test
    void namePlateIsEmptyOrTwoCopiedColours() {
        assertEquals(List.of(), plated(List.of()).namePlateRgb());
        java.util.ArrayList<Integer> rgb = new java.util.ArrayList<>(List.of(1, 0xFFFFFF));
        PlayerProgressionView view = plated(rgb);
        rgb.clear();
        assertEquals(List.of(1, 0xFFFFFF), view.namePlateRgb());
        assertThrows(UnsupportedOperationException.class, () -> view.namePlateRgb().add(4));
        for (List<Integer> invalid : List.of(List.of(1), List.of(1, 2, 3), List.of(-1, 2), List.of(1, 0x1000000))) {
            assertThrows(IllegalArgumentException.class, () -> plated(invalid));
        }
    }

    private static PlayerProgressionView plated(List<Integer> plate) {
        return new PlayerProgressionView(P, 1, 0, 112, 0, "✧", Optional.empty(), Optional.empty(), List.of(),
                "[✧1]", plate);
    }
}
