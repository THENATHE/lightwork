package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.IdleTextures;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureManager.class)
abstract class TextureManagerMixin implements IdleTextures.Textures {
    /** The entries' class is private to the game. */
    @Shadow @Final private Map<Identifier, ?> byPath;

    @Shadow
    public abstract TextureHandle getTexture(Identifier location);

    @Override
    public long lightwork$letGoIdleSince(long time) {
        long all = 0;
        for (Object entry : byPath.values()) {
            long bytes = ((IdleTextures.Entry) entry).lightwork$letGoIfIdleSince(time);
            if (bytes > 0) {
                IdleTextures.noteFreed(bytes);
                all += bytes;
            }
        }
        return all;
    }

    @Inject(method = "getTexture", at = @At("HEAD"), cancellable = true)
    private void lightwork$noteUse(Identifier location, CallbackInfoReturnable<TextureHandle> callback) {
        if (byPath.get(location) instanceof IdleTextures.Entry entry && !entry.lightwork$canBeUsed(IdleTextures.isInRenderPass())) {
            // for this one frame, which is better than the end of the game
            Minecraft.getInstance().execute(() -> getTexture(location));
            callback.setReturnValue(getTexture(MissingTextureAtlasSprite.getLocation()));
        }
    }
}
