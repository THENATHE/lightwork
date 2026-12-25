package com.thenathe.litelights.mixin.particles;

import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.particles.SizedSprites;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The particle atlas also gets the particles' sprites at the resource packs' pixel size, and several
 * drops or flakes in one picture. They are made from the sprite files, which an atlas file can't ask
 * for without a new entry in the game's registry of sprite sources, and a client-only mod shouldn't
 * add one.
 */
@Mixin(SpriteSourceList.class)
abstract class SpriteSourceListMixin {
    @Inject(method = "load", at = @At("RETURN"))
    private static void litelights$addSizedSprites(ResourceManager resources, Identifier atlas, CallbackInfoReturnable<SpriteSourceList> info,
                                                 @Local List<SpriteSource> sources) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        if (atlas.equals(AtlasIds.PARTICLES)) {
            sources.add(new SizedSprites());
        }
    }
}
