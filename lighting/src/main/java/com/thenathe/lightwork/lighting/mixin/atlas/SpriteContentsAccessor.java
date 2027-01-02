package com.thenathe.lightwork.lighting.mixin.atlas;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
    @Accessor("originalImage")
    NativeImage lightwork$originalImage();

    @Accessor("animatedTexture")
    SpriteContents.AnimatedTexture lightwork$animatedTexture();
}
