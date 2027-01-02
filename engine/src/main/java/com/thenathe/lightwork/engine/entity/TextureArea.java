package com.thenathe.lightwork.engine.entity;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;

/** Where on the bound texture a model's own is, in parts of the whole. */
record TextureArea(float u, float width, float v, float height) {
    static final TextureArea ALL = new TextureArea(0, 1, 0, 1);

    static TextureArea of(@Nullable TextureAtlasSprite sprite) {
        return sprite == null ? ALL : new TextureArea(sprite.getU0(), sprite.getU1() - sprite.getU0(), sprite.getV0(), sprite.getV1() - sprite.getV0());
    }
}
