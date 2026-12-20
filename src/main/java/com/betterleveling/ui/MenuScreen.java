package com.betterleveling.ui;

public enum MenuScreen {
    OVERVIEW("Level"),
    TODAY("Today"),
    DAILIES("Daily Challenges"),
    WARDROBE("Wardrobe");

    private final String title;

    MenuScreen(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
