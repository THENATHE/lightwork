package com.thenathe.headroom.mixin.meshterrain;

import com.thenathe.headroom.meshterrain.MeshTerrain;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderRegion.class)
abstract class RenderRegionMixin {
    @Inject(method = "removeSection", at = @At("RETURN"))
    private void headroom$forgetSection(RenderSection section, CallbackInfo callback) {
        MeshTerrain.forgetSection((RenderRegion) (Object) this, section.getSectionIndex());
    }

    @Inject(method = "delete", at = @At("HEAD"))
    private void headroom$forgetRegion(CallbackInfo callback) {
        MeshTerrain.forgetRegion((RenderRegion) (Object) this);
    }
}
