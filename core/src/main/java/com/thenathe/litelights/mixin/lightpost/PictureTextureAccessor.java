package com.thenathe.litelights.mixin.lightpost;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PictureInPictureRenderer.class)
interface PictureTextureAccessor {
    @Accessor("textureView")
    GpuTextureView litelights$textureView();
}
