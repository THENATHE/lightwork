package com.thenathe.lightwork.render.post;

import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.render.hdr.HdrOutput;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Smooth gradients: a still grain of half a step up or down wherever a shader writes a finer colour into the picture's
 * 8 bits, so that slow fades have no bands ({@code include/smooth_gradients.glsl}). The picture has them from its first
 * draw on, so a grain at the end alone would come too late. In half floats, with HDR or Soft highlights, nothing is
 * rounded on the way, and this stays out of it.
 */
public final class SmoothGradients {
    /** A hair under a whole step: a colour that is on a step already has to round back to it. */
    static final float STEP = 0.98f / 255.0f;

    private SmoothGradients() {
    }

    /** How far apart the lowest and the highest grain are, 0 for none. */
    public static float step() {
        return LightworkOptions.SMOOTH_GRADIENTS.on() && !HdrOutput.halfFloats() ? STEP : 0.0f;
    }

    /** The line under the row while the picture is in half floats, or null. */
    public static @Nullable Component status() {
        if (!LightworkOptions.SMOOTH_GRADIENTS.on() || !HdrOutput.halfFloats()) {
            return null;
        }
        return Component.translatable(HdrOutput.active() ? "lightwork.smooth_gradients.hdr" : "lightwork.smooth_gradients.soft_highlights");
    }
}
