package com.thenathe.litelights.mixin.render;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.compat.NoOitRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    /** The OIT result is composited into the main target: draw what the OIT stages had to leave out. */
    @Inject(method = "executeOit", at = @At("TAIL"))
    private void litelights$drawWithoutOit(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame,
                                           boolean hasWaterMask, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        NoOitRenderTypes.drawSkipped(featureFrame);
    }
}
