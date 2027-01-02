package com.thenathe.lightwork.lighting.ext;

import net.minecraft.client.renderer.texture.SpriteContents;

public interface SpriteContentsExt {
    boolean lightwork$isMeaningfullyAnimated();

    void lightwork$animatedTexture(SpriteContents.AnimatedTexture animatedTexture);
}
