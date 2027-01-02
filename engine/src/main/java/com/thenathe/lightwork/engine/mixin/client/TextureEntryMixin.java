package com.thenathe.lightwork.engine.mixin.client;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.lightwork.engine.client.IdleTextures;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.client.renderer.texture.TextureManager$Entry")
abstract class TextureEntryMixin implements IdleTextures.Entry {
    @Shadow @Final private Identifier identifier;
    @Shadow @Final private TextureProvider<?, TextureHandle> provider;
    @Shadow private @Nullable TextureHandle current;
    @Shadow private @Nullable CompletableFuture<?> pendingReload;
    @Unique private long lightwork$lastAsked = IdleTextures.now();
    @Unique private boolean lightwork$wasLetGo;
    /** Something asks for it in the middle of a pass, where it couldn't be read again. */
    @Unique private boolean lightwork$mustStay;

    @Override
    public long lightwork$letGoIfIdleSince(long time) {
        if (lightwork$mustStay || pendingReload != null || !(current instanceof TextureResources loaded) || provider instanceof ExternalTextureProvider
                || lightwork$lastAsked - time > 0 || !IdleTextures.isReadFromPacks(identifier)
                || !(loaded.textureView() instanceof IdleTextures.View view) || view.lightwork$lastUse() - time > 0) {
            return 0;
        }
        GpuTexture texture = loaded.texture();
        long bytes = (long) texture.getWidth(0) * texture.getHeight(0) * texture.getDepthOrLayers() * texture.getFormat().blockSize();
        if (bytes < IdleTextures.SMALLEST) {
            return 0;
        }
        provider.releaseTexture(current);
        current = null;
        lightwork$wasLetGo = true;
        return bytes;
    }

    @Override
    public boolean lightwork$canBeUsed(boolean isInRenderPass) {
        long now = IdleTextures.now();
        // who asks before the pass as well has it read by then
        lightwork$mustStay |= isInRenderPass && lightwork$lastAsked != now;
        lightwork$lastAsked = now;
        if (lightwork$wasLetGo) {
            if (current == null && isInRenderPass) {
                return false;
            }
            lightwork$wasLetGo = false;
            IdleTextures.noteReadAgain();
        }
        return true;
    }
}
