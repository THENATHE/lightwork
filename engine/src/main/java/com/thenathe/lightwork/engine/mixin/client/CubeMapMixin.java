package com.thenathe.lightwork.engine.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The panorama asks for its texture in its pass, too late to read it again. */
@Mixin(CubeMap.class)
abstract class CubeMapMixin {
    @Shadow @Final private Identifier location;

    @Inject(method = "render", at = @At("HEAD"))
    private void lightwork$askBeforePass(CallbackInfo callback) {
        Minecraft.getInstance().getTextureManager().getTexture(location);
    }
}
