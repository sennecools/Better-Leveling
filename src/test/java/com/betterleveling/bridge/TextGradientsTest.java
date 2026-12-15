package com.betterleveling.bridge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextGradientsTest {

    @Test
    void interpolatesEndpointsAndMidpoint() {
        List<Integer> stops = List.of(0x000000, 0xFFFFFF);
        assertEquals(0x000000, TextGradients.interpolate(stops, 0, 3));
        assertEquals(0x808080, TextGradients.interpolate(stops, 1, 3));
        assertEquals(0xFFFFFF, TextGradients.interpolate(stops, 2, 3));
        assertEquals(0x123456, TextGradients.interpolate(List.of(0x123456), 5, 10));
        assertEquals(0x00FF00, TextGradients.interpolate(List.of(0xFF0000, 0x00FF00, 0x0000FF), 2, 5));
    }
}
