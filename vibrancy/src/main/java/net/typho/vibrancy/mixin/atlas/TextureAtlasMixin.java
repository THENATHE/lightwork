package net.typho.vibrancy.mixin.atlas;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
    @Shadow
    @Final
    private Identifier location;

    @Inject(method = "clearTextureData", at = @At("HEAD"))
    private void vibrancy$spritesClosing(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            SurfaceShading.spritesClosing(location);
        }
    }
}
