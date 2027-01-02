package com.thenathe.lightwork.api;

import com.mojang.renderpearl.api.commands.RenderPass;

/** The frame core is drawing: the LightworkFrame block's values (docs/ARCHITECTURE.md, "The LightworkFrame block"). */
public interface FrameAccess {
    /** This frame's feature bits (LightworkFlags.x, {@link FrameBits}), as far as they are set when asked. */
    int featureFlags();

    /**
     * Sets feature bits of a module's own ({@link FrameBits}) in this frame's block. Only during
     * {@link ModuleEvents#FRAME_UPDATE}, before the block is uploaded; the per-dimension switches
     * run after it and may still clear them.
     */
    void addFeatureFlags(int bits);

    /** Binds Lightwork's world uniforms (the LightworkFrame block, shadow maps, materials) on a pass of the caller's own. */
    void bindWorldUniforms(RenderPass pass);

    /** The camera and matrices the level is drawn with this frame. */
    CameraView camera();

    /** How much daylight there is this frame, from the sun's height: 0 at night to 1 by day (LightworkSunColor.a). */
    float daylight();
}
