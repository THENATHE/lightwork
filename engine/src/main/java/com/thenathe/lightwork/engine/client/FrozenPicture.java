package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the picture of the world while the game is paused, and shows it in place of drawing the same picture again. Only behind
 * the pause menu itself: the screens it leads to have settings that change the picture.
 */
public final class FrozenPicture {
    private static final Counter DRAWN = Counter.of("client.menu_freeze.drawn");
    private static final Counter SHOWN = Counter.of("client.menu_freeze.shown");
    /** Frames drawn as usual first, for effects that need a few to settle. */
    private static final int SETTLING = 20;

    private @Nullable GpuTexture picture;
    private boolean hasPicture;
    private int pausedFrames;
    private boolean isShown;

    /** Called for each frame with a world in it. True if the world needn't be drawn. */
    public boolean show(Minecraft client, RenderTarget target) {
        isShown = false;
        if (!ClientRows.MENU_FREEZE.isActive() || !client.isPaused() || !(client.gui.screen() instanceof PauseScreen) || client.gui.overlay() != null) {
            forget();
            return false;
        }
        GpuTexture color = target.getColorTexture();
        if (hasPicture && (picture.getWidth(0) != color.getWidth(0) || picture.getHeight(0) != color.getHeight(0)
                || picture.getFormat() != color.getFormat())) {
            forget();
        }
        if (hasPicture) {
            copy(picture, color);
            isShown = true;
            SHOWN.add();
        }
        return isShown;
    }

    public boolean isShown() {
        return isShown;
    }

    /** With the world and its effects drawn, and nothing of the screen yet. */
    public void drawn(Minecraft client, RenderTarget target) {
        if (isShown) {
            return;
        }
        DRAWN.add();
        if (!ClientRows.MENU_FREEZE.isActive() || !client.isPaused() || !(client.gui.screen() instanceof PauseScreen) || ++pausedFrames < SETTLING) {
            return;
        }
        GpuTexture color = target.getColorTexture();
        if (picture == null) {
            picture = RenderSystem.getDevice().createTexture(() -> "Picture behind the pause menu", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC,
                    color.getFormat(), color.getWidth(0), color.getHeight(0), 1, 1);
        }
        copy(color, picture);
        hasPicture = true;
    }

    /** Gives the memory back as well. */
    public void forget() {
        hasPicture = false;
        pausedFrames = 0;
        if (picture != null) {
            picture.close();
            picture = null;
        }
    }

    private static void copy(GpuTexture from, GpuTexture to) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from, to, 0, 0, 0, 0, 0, from.getWidth(0), from.getHeight(0));
    }
}
