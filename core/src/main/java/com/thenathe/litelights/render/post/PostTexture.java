package com.thenathe.litelights.render.post;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.ScreenTexture;
import com.thenathe.litelights.render.hdr.HdrOutput;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A screen-sized texture for a post pass, at the screen's size divided by a whole number. It is
 * created on first use and only made again when the window size changes, or HDR changes the format of
 * one that holds the picture, so passes never allocate per frame.
 */
public final class PostTexture implements ScreenTexture {
    private static final int USAGE = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT
        | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC;

    /** Every one that holds a texture now, for {@link #closeAll}. Render thread only. */
    private static final Set<PostTexture> OPEN = Collections.newSetFromMap(new IdentityHashMap<>());

    private final String label;
    /** Null for one that holds the picture, whose format HDR decides. */
    private final @Nullable GpuFormat format;
    private final int divisor;
    private @Nullable GpuTexture texture;
    private @Nullable GpuTextureView view;

    public PostTexture(String label, @Nullable GpuFormat format, int divisor) {
        this.label = label;
        this.format = format;
        this.divisor = divisor;
    }

    /** One in the main target's own format ({@link HdrOutput#pictureFormat}), for a copy or a next version of the picture. */
    public static PostTexture forPicture(String label) {
        return new PostTexture(label, null, 1);
    }

    /** The texture for a screen of this size, made again only if the size or the picture's format changed. */
    @Override
    public GpuTextureView ensure(int screenWidth, int screenHeight) {
        int width = Math.max(1, screenWidth / divisor);
        int height = Math.max(1, screenHeight / divisor);
        GpuFormat wanted = format != null ? format : HdrOutput.pictureFormat();
        if (texture == null || view == null || texture.isClosed() || texture.getWidth(0) != width || texture.getHeight(0) != height
            || texture.getFormat() != wanted) {
            close();
            var device = RenderSystem.getDevice();
            texture = device.createTexture("LiteLights " + label, USAGE, wanted, width, height, 1, 1);
            view = device.createTextureView(texture);
            OPEN.add(this);
        }
        return view;
    }

    @Override
    public GpuTexture texture() {
        if (texture == null) {
            throw new IllegalStateException(label + " used before ensure()");
        }
        return texture;
    }

    @Override
    public GpuTextureView view() {
        if (view == null) {
            throw new IllegalStateException(label + " used before ensure()");
        }
        return view;
    }

    @Override
    public int width() {
        return texture == null ? 1 : texture.getWidth(0);
    }

    @Override
    public int height() {
        return texture == null ? 1 : texture.getHeight(0);
    }

    /** The graphics device is about to close: every texture goes, whichever pass it belongs to. */
    public static void closeAll() {
        for (PostTexture open : List.copyOf(OPEN)) {
            open.close();
        }
    }

    @Override
    public void close() {
        OPEN.remove(this);
        if (view != null) {
            view.close();
            view = null;
        }
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
}
