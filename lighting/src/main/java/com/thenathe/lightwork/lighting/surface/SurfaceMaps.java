package com.thenathe.lightwork.lighting.surface;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.thenathe.lightwork.lighting.surface.SurfaceTexels.Slopes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * What a resource pack itself says about a texture, null where it says nothing. Packs for shaders have two more images beside
 * a block's texture, in the public LabPBR layout: {@code <name>_n.png} with the way each texel leans in red and green and its
 * height in alpha, and {@code <name>_s.png} with its smoothness in red.
 */
public record SurfaceMaps(float @Nullable [] heights, @Nullable Slopes slopes, float @Nullable [] roughness) {
    static final SurfaceMaps NONE = new SurfaceMaps(null, null, null);

    private static final Logger LOGGER = LogUtils.getLogger();
    /** LabPBR's black is a quarter of a block deep, this mod's a sixteenth. */
    private static final float LAB_DEPTH = 4.0F;

    /** {@code withRelief} is whether anything is made of heights and slopes. */
    static SurfaceMaps read(ResourceManager resources, Identifier texture, int width, int height, boolean withRelief) {
        int[] normals = withRelief ? readImage(resources, texture.withPath(path -> "textures/" + path + "_n.png"), width, height) : null;
        int[] specular = readImage(resources, texture.withPath(path -> "textures/" + path + "_s.png"), width, height);

        if (normals == null && specular == null) {
            return NONE;
        }

        return new SurfaceMaps(
                normals == null ? null : heights(normals),
                normals == null ? null : slopes(normals),
                specular == null ? null : roughness(specular)
        );
    }

    /**
     * How shiny a pack's {@code _s} image makes each texel of a texture, 0 to 255, or null without one. That image is of the
     * whole surface, while this is only of what stands out on it, so it falls faster than the smoothness does.
     */
    public static int @Nullable [] readShine(ResourceManager resources, Identifier texture, int width, int height) {
        int[] specular = readImage(resources, texture.withPath(path -> "textures/" + path + "_s.png"), width, height);
        return specular == null ? null : shine(specular);
    }

    static int[] shine(int[] specular) {
        var shine = new int[specular.length];

        for (int i = 0; i < shine.length; i++) {
            int smoothness = ARGB.red(specular[i]);
            shine[i] = Math.round(smoothness * smoothness / 255.0F);
        }

        return shine;
    }

    /** An image that is only a height, brighter being higher. Null if it doesn't fit the texture. */
    static float @Nullable [] readHeights(ResourceManager resources, Identifier image, int width, int height) {
        int[] pixels = readImage(resources, image.withPath(path -> "textures/" + path + ".png"), width, height);

        if (pixels == null) {
            return null;
        }

        var heights = new float[pixels.length];

        for (int i = 0; i < heights.length; i++) {
            heights[i] = ARGB.red(pixels[i]) / 255.0F;
        }

        return heights;
    }

    /** The first frame of an image, null if there is none of that size. */
    private static int @Nullable [] readImage(ResourceManager resources, Identifier file, int width, int height) {
        var resource = resources.getResource(file);

        if (resource.isEmpty()) {
            return null;
        }

        try (var stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            if (image.getWidth() != width || image.getHeight() % height != 0) {
                LOGGER.warn("(Lightwork lighting) Leaving out {} from {}: it has {} by {} pixels, and its texture {} by {}",
                        file, resource.get().sourcePackId(), image.getWidth(), image.getHeight(), width, height);
                return null;
            }

            var pixels = new int[width * height];

            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = image.getPixel(i % width, i / width);
            }

            return pixels;
        } catch (Exception e) {
            LOGGER.error("(Lightwork lighting) Skipping {} from {}", file, resource.get().sourcePackId(), e);
            return null;
        }
    }

    /** Null if all of it is at one height, which is how images without heights are saved. */
    static float @Nullable [] heights(int[] normals) {
        var depths = new float[normals.length];
        float deepest = 0.0F;
        float highest = Float.MAX_VALUE;

        for (int i = 0; i < depths.length; i++) {
            depths[i] = (1.0F - ARGB.alpha(normals[i]) / 255.0F) * LAB_DEPTH;
            deepest = Math.max(deepest, depths[i]);
            highest = Math.min(highest, depths[i]);
        }

        if (deepest - highest < 0.01F) {
            return null;
        }

        // deeper ones than there is room for keep their shape
        for (int i = 0; i < depths.length; i++) {
            depths[i] = 1.0F - depths[i] / Math.max(deepest, 1.0F);
        }

        return depths;
    }

    /** Red leans to the right and green downwards. The third part of the direction is left out, as they are all as long as 1. */
    static Slopes slopes(int[] normals) {
        var alongU = new float[normals.length];
        var alongV = new float[normals.length];

        for (int i = 0; i < normals.length; i++) {
            float right = (ARGB.red(normals[i]) - 128) / 127.0F;
            float down = (ARGB.green(normals[i]) - 128) / 127.0F;
            float out = (float) Math.sqrt(Math.max(1.0F - right * right - down * down, 0.04F));
            // a surface that leans to the right falls that way
            alongU[i] = -right / out;
            alongV[i] = -down / out;
        }

        return new Slopes(alongU, alongV);
    }

    static float[] roughness(int[] specular) {
        var roughness = new float[specular.length];

        for (int i = 0; i < roughness.length; i++) {
            roughness[i] = 1.0F - ARGB.red(specular[i]) / 255.0F;
        }

        return roughness;
    }
}
