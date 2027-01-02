package com.thenathe.lightwork.mixin.render;

import com.thenathe.lightwork.api.ModuleEvents;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.PackResolution;
import com.thenathe.lightwork.render.feature.particles.ParticleSystem;
import com.thenathe.lightwork.render.feature.water.WaterRenderer;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Atlases were stitched again (start-up, resource reload): the material texture follows the block
 * atlas layout, water reads its fluid sprites and large textures again, and the particle sprites
 * of water and the particle system have moved.
 */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
    @Inject(method = "upload", at = @At("TAIL"))
    private void lightwork$atlasUploaded(SpriteLoader.Preparations preparations, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        TextureAtlas atlas = (TextureAtlas) (Object) this;
        if (atlas.location().equals(TextureAtlas.LOCATION_BLOCKS)) {
            PackResolution.onBlockAtlasUploaded(preparations.regions());
            LightworkRenderer.get().onBlockAtlasUploaded(atlas, preparations.width(), preparations.height(), preparations.regions());
            ModuleEvents.BLOCK_ATLAS_STITCHED.invoker().onBlockAtlasStitched(atlas);
        }
        WaterRenderer.get().onAtlasUploaded(atlas, preparations.regions());
        ParticleSystem.get().onAtlasUploaded(atlas);
    }
}
