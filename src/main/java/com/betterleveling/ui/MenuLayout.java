package com.betterleveling.ui;

final class MenuLayout {

    static final int ROW = 9;

    private MenuLayout() {
    }

    /** Slots for count (0..9) items centred in the row; even counts leave the middle column empty. */
    static int[] centered(int row, int count) {
        if (count < 0 || count > ROW) {
            throw new IllegalArgumentException("count must be 0..9: " + count);
        }
        int[] slots = new int[count];
        int first = (ROW - count) / 2;
        boolean gap = count % 2 == 0 && count < ROW - 1;
        for (int i = 0; i < count; i++) {
            int column = first + i;
            if (gap) {
                column = i < count / 2 ? 4 - count / 2 + i : 5 + i - count / 2;
            }
            slots[i] = row * ROW + column;
        }
        return slots;
    }

    static int pages(int entries, int perPage) {
        return Math.max(1, Math.ceilDiv(entries, perPage));
    }
}
