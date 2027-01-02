package com.thenathe.lightwork.lighting.rt;

import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.Map;

/**
 * The lamps that rays can be sent to, for shaders that look at all of them at once. {@code lamps} is where their
 * {@code TracedLight}s are on the graphics card, one after the other, and {@code numbers} which of them is whose.
 */
public record LampTable(long scene, long lamps, Map<RaytracedLight, Integer> numbers) {
}
