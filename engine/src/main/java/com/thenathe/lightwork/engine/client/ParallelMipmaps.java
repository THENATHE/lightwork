package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Makes the smaller sizes of an atlas's textures on every free thread. The game does each atlas on one, texture by texture. */
public final class ParallelMipmaps {
    private static final Counter PARTS = Counter.of("client.mipmaps.parts");
    private static final int PART_SIZE = 32;

    private ParallelMipmaps() {
    }

    /** Each texture is changed by one thread only, and they don't depend on each other. */
    public static CompletableFuture<Void> make(Collection<TextureAtlasSprite> sprites, int mipLevel, Executor executor) {
        List<TextureAtlasSprite> all = new ArrayList<>(sprites);
        List<CompletableFuture<Void>> parts = new ArrayList<>();
        for (int start = 0; start < all.size(); start += PART_SIZE) {
            List<TextureAtlasSprite> part = all.subList(start, Math.min(start + PART_SIZE, all.size()));
            parts.add(CompletableFuture.runAsync(() -> part.forEach(sprite -> sprite.contents().increaseMipLevel(mipLevel)), executor));
        }
        PARTS.add(parts.size());
        return CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new));
    }
}
