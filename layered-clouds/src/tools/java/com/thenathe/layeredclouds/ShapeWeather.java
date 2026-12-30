package com.thenathe.layeredclouds;

import java.util.List;

/**
 * The weathers the shape viewer shows. The storms' numbers lie within what Lightwork hands the library: vanilla's rain
 * and thunder from its {@code VanillaWeatherSky}, and one storm on its own from its {@code RegionalSky} (Almanac's).
 */
enum ShapeWeather {
    CLEAR("Clear", "No rain anywhere."),
    RAIN("Rain", "Vanilla rain: a deck over the whole sky, and a core of heavier rain that raises storm masses."),
    THUNDER("Thunder", "Vanilla thunder: the rain deck, darker, with a thunderstorm 1,200 blocks in radius over the middle."),
    ONE_STORM("One storm", "A regional storm 700 blocks in radius (Almanac's weather) with fair weather round it.");

    /** The share of the sky vanilla rain's deck asks to cover. */
    private static final float RAIN_DECK = 0.97f;

    final String label;
    final String about;

    ShapeWeather(String label, String about) {
        this.label = label;
        this.about = about;
    }

    /** The weather over a sky, its storm's ragged edge drawn from the sky's number and its middle at cloud space's 0, 0. */
    LayeredWeather over(int skyNumber) {
        return switch (this) {
            case CLEAR -> LayeredWeather.CLEAR;
            case RAIN -> LayeredWeather.of(RAIN_DECK, 0.35f, List.of(rainCore(skyNumber)));
            case THUNDER -> LayeredWeather.of(RAIN_DECK, 0.8f, List.of(rainCore(skyNumber),
                storm(100L + skyNumber, 1_200.0, 1.25, 0.5, 1.0, 0.85f, true)));
            case ONE_STORM -> LayeredWeather.of(0.0f, 0.0f, List.of(
                storm(200L + skyNumber, 700.0, 1.3, 0.8, 1.12, 1.0f, false),
                storm(300L + skyNumber, 595.0, 1.3, 0.6, 1.12, 0.9f, true)));
        };
    }

    private static LayeredWeather.StormArea rainCore(int skyNumber) {
        return storm(skyNumber, 4_000.0, 1.5, 0.5, 1.0, 0.6f, false);
    }

    private static LayeredWeather.StormArea storm(long id, double radius, double stretch, double inner, double outer, float strength,
                                                  boolean thunder) {
        double stretchRoot = Math.sqrt(stretch);
        return new LayeredWeather.StormArea(id, 0.0, 0.0, 0.4, radius * stretchRoot, radius / stretchRoot, inner, outer, 1.0f, strength,
            thunder, List.of());
    }
}
