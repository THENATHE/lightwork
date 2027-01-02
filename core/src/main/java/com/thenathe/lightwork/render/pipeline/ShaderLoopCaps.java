package com.thenathe.lightwork.render.pipeline;

import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.config.AlwaysOn;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Shader loop safety caps. Loops in Lightwork's shaders whose count comes
 * from uniform data stop at a fixed number of passes while {@code LIGHTWORK_LOOP_CAPS} is defined
 * (shaders/include/loop_caps.glsl), so data that arrives corrupted can't keep the GPU looping until
 * the driver gives up. The define is a {@link ReloadDefines} switch: fixed when the shaders compile,
 * so no uniform can turn it off. For a driver that has trouble with the caps they can be left out for
 * a start with {@code -Dlightwork.off=general.shader_loop_caps}.
 */
public final class ShaderLoopCaps {
    public static final Identifier INCLUDE = LightworkClient.id("loop_caps.glsl");
    public static final String DEFINE = "LIGHTWORK_LOOP_CAPS";

    private ShaderLoopCaps() {
    }

    public static void register() {
        ReloadDefines.register(INCLUDE, DEFINE, AlwaysOn.SHADER_LOOP_CAPS::isOn);
    }

    /** For the start-up log and QA: "on", "off", or null before the include was read. */
    public static @Nullable String builtState() {
        Boolean built = ReloadDefines.built(DEFINE);
        return built == null ? null : built ? "on" : "off";
    }
}
