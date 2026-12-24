package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureProvider2d.class)
abstract class TextureFromFileMixin {
    @Inject(method = "createTexture(Lnet/minecraft/client/renderer/texture/TextureContents;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/TextureResources;",
            at = @At("RETURN"))
    private void headroom$remember(TextureContents contents, Identifier id, CallbackInfoReturnable<TextureResources> callback) {
        if (!VulkanOnly.switchedOff()) {
            MobInstancing.onTextureFromFile(callback.getReturnValue());
        }
    }
}
