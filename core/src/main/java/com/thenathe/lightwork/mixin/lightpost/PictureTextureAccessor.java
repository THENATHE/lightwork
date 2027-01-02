package com.thenathe.lightwork.mixin.lightpost;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PictureInPictureRenderer.class)
interface PictureTextureAccessor {
    @Accessor("textureView")
    GpuTextureView lightwork$textureView();
}
