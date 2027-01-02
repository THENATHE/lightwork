package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TextureCap;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteResourceLoader.class)
interface SpriteSizeMixin {
    @WrapOperation(method = "lambda$create$0", at = @At(value = "NEW",
            target = "(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)Lnet/minecraft/client/renderer/texture/SpriteContents;"))
    private static SpriteContents lightwork$shrink(Identifier name, FrameSize frame, NativeImage image, Optional<?> animation, List<?> metadata,
                                                  Optional<?> texture, Operation<SpriteContents> original) {
        int divisor = VulkanOnly.switchedOff() ? 1 : TextureCap.divisor(name, frame);
        return divisor == 1 ? original.call(name, frame, image, animation, metadata, texture)
                : original.call(name, new FrameSize(frame.width() / divisor, frame.height() / divisor), TextureCap.shrink(image, divisor), animation, metadata, texture);
    }
}
