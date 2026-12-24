package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.SpritePixels;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
abstract class AtlasUploadMixin {
    @Shadow private List<TextureAtlasSprite> sprites;

    @Inject(method = "upload", at = @At("TAIL"))
    private void headroom$notePixels(CallbackInfo callback) {
        SpritePixels.uploaded((TextureAtlas) (Object) this, sprites);
    }
}
