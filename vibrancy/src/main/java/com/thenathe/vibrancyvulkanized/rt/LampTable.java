package com.thenathe.vibrancyvulkanized.rt;

import java.util.Map;
import net.typho.vibrancy.storage.RaytracedLight;

/**
 * The lamps that rays can be sent to, for shaders that look at all of them at once. {@code lamps} is where their
 * {@code TracedLight}s are on the graphics card, one after the other, and {@code numbers} which of them is whose.
 */
public record LampTable(long scene, long lamps, Map<RaytracedLight, Integer> numbers) {
}
