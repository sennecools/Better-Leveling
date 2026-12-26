package com.betterleveling.ui;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuLayoutTest {

    @Test
    void centresWithinTheRow() {
        assertArrayEquals(new int[] {13}, MenuLayout.centered(1, 1));
        assertArrayEquals(new int[] {12, 14}, MenuLayout.centered(1, 2));
        assertArrayEquals(new int[] {12, 13, 14}, MenuLayout.centered(1, 3));
        assertArrayEquals(new int[] {29, 30, 32, 33}, MenuLayout.centered(3, 4));
    }

    @Test
    void everyCountFitsOneRowWithoutOverlap() {
        for (int count = 0; count <= 9; count++) {
            int[] slots = MenuLayout.centered(1, count);
            assertEquals(count, Arrays.stream(slots).distinct().filter(s -> s >= 9 && s < 18).count());
        }
    }

    @Test
    void countsPages() {
        assertEquals(1, MenuLayout.pages(0, 36));
        assertEquals(1, MenuLayout.pages(36, 36));
        assertEquals(2, MenuLayout.pages(37, 36));
    }

    @Test
    void builtInSizedCategoriesStayOnOnePage() {
        for (int count = 1; count <= 20; count++) {
            assertEquals(1, MenuLayout.pages(count, 36), count + " entries");
        }
    }

    @Test
    void largeCatalogsOpenANewPageOnlyWhenTheLastOneIsFull() {
        for (int full = 1; full <= 5; full++) {
            assertEquals(full, MenuLayout.pages(full * 36, 36), full + " full pages");
            assertEquals(full + 1, MenuLayout.pages(full * 36 + 1, 36), full + " full pages and one entry");
        }
    }
}
