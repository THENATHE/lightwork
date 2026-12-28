package net.typho.vibrancy.storage;

import com.thenathe.vibrancyvulkanized.render.LampPatches;
import org.jspecify.annotations.Nullable;

/** {@link LampPatches.Sharing} with the lights whose rays a lamp goes by, which are null where that has no spot. */
public record SharedShadows(int closedSides, @Nullable RaytracedLight light, @Nullable RaytracedLight upwards, int axis) {
}
