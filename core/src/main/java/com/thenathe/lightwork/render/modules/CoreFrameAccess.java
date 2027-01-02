package com.thenathe.lightwork.render.modules;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.CameraView;
import com.thenathe.lightwork.api.FrameAccess;
import com.thenathe.lightwork.render.LightworkRenderer;

/** The frame the renderer is filling, for the modules. */
final class CoreFrameAccess implements FrameAccess {
    @Override
    public int featureFlags() {
        return LightworkRenderer.get().frame().featureFlags;
    }

    @Override
    public void addFeatureFlags(int bits) {
        LightworkRenderer.get().frame().featureFlags |= bits;
    }

    @Override
    public void bindWorldUniforms(RenderPass pass) {
        LightworkRenderer.get().bindWorldUniforms(pass);
    }

    @Override
    public CameraView camera() {
        return LightworkRenderer.get().cameraView();
    }

    @Override
    public float daylight() {
        return LightworkRenderer.get().frame().sunColor.w;
    }
}
