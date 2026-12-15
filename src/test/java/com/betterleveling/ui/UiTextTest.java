package com.betterleveling.ui;

import com.betterleveling.core.progression.XpSource;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UiTextTest {

    @Test
    void labelsEnumNames() {
        assertEquals("Daily challenge", UiText.label(XpSource.DAILY_CHALLENGE));
    }

    @Test
    void drawsProgressBars() {
        assertEquals("|||||..............." + " 25%", UiText.progressBar(25, 100));
        assertEquals("|".repeat(20) + " 100%", UiText.progressBar(500, 100));
        assertEquals(".".repeat(20) + " 0%", UiText.progressBar(0, 100));
    }

    @Test
    void countsDownToTheNextGameDay() {
        assertEquals("12h 0m", UiText.untilReset(Instant.parse("2026-12-15T12:00:00Z"), ZoneId.of("UTC")));
        assertEquals("0h 1m", UiText.untilReset(Instant.parse("2026-12-15T23:59:30Z"), ZoneId.of("UTC")));
        assertEquals("11h 0m", UiText.untilReset(Instant.parse("2026-12-15T12:00:00Z"), ZoneId.of("Europe/Brussels")));
    }
}
