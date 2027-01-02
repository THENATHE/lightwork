/**
 * The clouds' sky: where clouds are, how big and how tall, and how they grow, shrink and move.
 * It draws nothing. The Layered clouds read its storms and weather (LayeredSkyWeather), and either
 * Lightwork's own sky ({@link com.thenathe.lightwork.clouds.field.VanillaWeatherSky}) or a
 * weather mod fills its input ({@link com.thenathe.lightwork.clouds.field.CloudSky}).
 *
 * <p>Kept free of the game's classes and of the rest of Lightwork (only plain Java and the
 * nullness annotations), so it can become a module of its own when the build is split, and its
 * tests need no game. See docs/CLOUDS-FIELD.md.
 */
package com.thenathe.lightwork.clouds.field;
