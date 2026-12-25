package com.thenathe.litelights.render.feature.particles;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.feature.water.splash.WaterParticleSprites;
import com.thenathe.litelights.render.feature.weather.SoftRainSplash;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * Makes the particles' pictures while the particle atlas is put together: every sprite at every size
 * its particles are drawn at on the packs' {@link ParticleGrid}, one texel to a pixel, and the groups
 * of several drops or flakes ({@link DropGroups}) at each of theirs. They are made from the sprite
 * files, so they follow a resource pack that changes those. An animated sprite has no such pictures:
 * it is drawn as it is, and rain or snow that uses one falls one by one.
 */
public final class SizedSprites implements SpriteSource {
    private final MapCodec<SizedSprites> codec = MapCodec.unit(this);

    /** A picture as colours in rows from the top, ARGB. */
    record Picture(int[] argb, int width, int height) {
    }

    @Override
    public void run(ResourceManager resources, Output output) {
        Pictures files = new Pictures(resources);
        ParticleGrid grid = ParticleGrid.read(resources);
        for (ParticleKind kind : ParticleKind.all()) {
            for (int size = 0; size < grid.pictures(kind); size++) {
                for (int frame = 0; frame < kind.sprites.size(); frame++) {
                    Picture picture = picture(grid, kind, size, frame, files);
                    if (picture != null) {
                        add(output, id(kind, size, frame), picture);
                    }
                }
            }
        }
        for (ParticleSprites.Decal decal : ParticleSprites.Decal.values()) {
            int across = decalAcross(grid);
            for (String name : decal.spriteNames()) {
                addSized(output, name, across, files);
            }
        }
        for (String name : SoftRainSplash.spriteNames()) {
            addSizes(output, name, SoftRainSplash.mostAcross(grid.packTexels()), files);
        }
        for (WaterParticleSprites.Set set : WaterParticleSprites.Set.values()) {
            for (String name : set.spriteNames()) {
                if (!set.keepsItsSize()) {
                    addSizes(output, name, ParticleGrid.MOST_ACROSS, files);
                    continue;
                }
                Picture file = files.get(name);
                if (file != null) {
                    int across = set.across(file.width, grid.waterTexels());
                    add(output, steppedId(name), resize(file, across, across));
                }
            }
        }
    }

    private static void addSizes(Output output, String name, int most, Pictures files) {
        for (int across = 1; across <= most; across++) {
            addSized(output, name, across, files);
        }
    }

    private static void addSized(Output output, String name, int across, Pictures files) {
        Picture file = files.get(name);
        if (file != null) {
            add(output, id(name, across), resize(file, across, across));
        }
    }

    private static void add(Output output, Identifier id, Picture picture) {
        output.add(id, loader -> new SpriteContents(id, new FrameSize(picture.width, picture.height), image(picture)));
    }

    /** The picture of a sprite this many pixels across. */
    public static Identifier id(String name, int across) {
        return LiteLightsClient.id("sized/" + name + "_" + across);
    }

    /** The picture of a sprite that is always as large (the Advanced splash's). */
    public static Identifier steppedId(String name) {
        return LiteLightsClient.id("sized/" + name);
    }

    static Identifier id(ParticleKind kind, int size, int frame) {
        return LiteLightsClient.id("sized/kind/" + kind.name + "_" + frame + "_" + size);
    }

    /** A burn mark covers a block's face: a pixel to a texel, or to two or more where those are finer than any particle's. */
    static int decalAcross(ParticleGrid grid) {
        return Math.max(1, Math.round(1.0f / ParticleGrid.pixelSize(grid.packTexels(), 0.0f)));
    }

    /** One of a kind's pictures, or null if a sprite it needs can't be used. */
    static @Nullable Picture picture(ParticleGrid grid, ParticleKind kind, int size, int frame, Pictures files) {
        int width = grid.pictureWidth(kind, size);
        int height = grid.pictureHeight(kind, size);
        if (kind.groupSize == 1) {
            Picture file = files.get(source(kind, width).get(frame));
            return file == null ? null : resize(file, width, height);
        }
        DropGroupLayout layout = grid.layout(kind, frame, size);
        int[] argb = new int[layout.columns * layout.rows];
        for (int member = 0; member < layout.size(); member++) {
            Picture single = picture(grid, kind.member, size, layout.frame[member], files);
            if (single == null) {
                return null;
            }
            lay(single, argb, layout.columns, layout.column[member], layout.row[member]);
        }
        return new Picture(argb, layout.columns, layout.rows);
    }

    /** The finer sprites, where a kind has them and it is drawn with more pixels than the others have. */
    private static List<String> source(ParticleKind kind, int across) {
        return across > ParticleKind.PLAIN_SPRITE_PIXELS ? kind.fineSprites : kind.sprites;
    }

    /** Lays a picture on another, leaving what is already there under its clear pixels. */
    private static void lay(Picture picture, int[] argb, int width, int left, int top) {
        for (int y = 0; y < picture.height; y++) {
            for (int x = 0; x < picture.width; x++) {
                int color = picture.argb[y * picture.width + x];
                if (color >>> 24 != 0) {
                    argb[(top + y) * width + left + x] = color;
                }
            }
        }
    }

    private static NativeImage image(Picture picture) {
        NativeImage image = new NativeImage(picture.width, picture.height, false);
        for (int y = 0; y < picture.height; y++) {
            for (int x = 0; x < picture.width; x++) {
                image.setPixel(x, y, picture.argb[y * picture.width + x]);
            }
        }
        return image;
    }

    @Override
    public MapCodec<? extends SpriteSource> codec() {
        return codec;
    }

    /**
     * The picture with this many pixels. More than it has: each shows the one it lies on. Fewer: each
     * shows the average of the ones it covers, as solid as the picture is at its most solid, and a
     * picture without soft edges keeps none.
     */
    static Picture resize(Picture from, int width, int height) {
        if (width == from.width && height == from.height) {
            return from;
        }
        int[] argb = new int[width * height];
        if (width >= from.width && height >= from.height) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    argb[y * width + x] = from.argb[(2 * y + 1) * from.height / (2 * height) * from.width + (2 * x + 1) * from.width / (2 * width)];
                }
            }
            return new Picture(argb, width, height);
        }
        float[] alpha = new float[width * height];
        float mostSolid = 0.0f;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = y * width + x;
                argb[pixel] = average(from, x * from.width / (float) width, (x + 1) * from.width / (float) width,
                    y * from.height / (float) height, (y + 1) * from.height / (float) height);
                alpha[pixel] = argb[pixel] >>> 24;
                mostSolid = Math.max(mostSolid, alpha[pixel]);
            }
        }
        int solid = solid(from);
        boolean hard = !hasSoftEdges(from, solid);
        for (int pixel = 0; pixel < argb.length; pixel++) {
            float share = mostSolid == 0.0f ? 0.0f : alpha[pixel] / mostSolid;
            if (hard) {
                share = share < 0.5f ? 0.0f : 1.0f;
            }
            argb[pixel] = Math.round(share * solid) << 24 | argb[pixel] & 0x00FFFFFF;
        }
        return new Picture(argb, width, height);
    }

    /** The average of part of a picture, its colour weighted by how solid it is. */
    private static int average(Picture picture, float left, float right, float top, float bottom) {
        float red = 0.0f;
        float green = 0.0f;
        float blue = 0.0f;
        float solid = 0.0f;
        for (int y = (int) top; y < Math.min(picture.height, (int) Math.ceil(bottom)); y++) {
            float tall = Math.min(bottom, y + 1) - Math.max(top, y);
            for (int x = (int) left; x < Math.min(picture.width, (int) Math.ceil(right)); x++) {
                int color = picture.argb[y * picture.width + x];
                float weight = tall * (Math.min(right, x + 1) - Math.max(left, x)) * (color >>> 24);
                red += weight * (color >> 16 & 255);
                green += weight * (color >> 8 & 255);
                blue += weight * (color & 255);
                solid += weight;
            }
        }
        if (solid <= 0.0f) {
            return 0;
        }
        int alpha = Math.round(solid / ((right - left) * (bottom - top)));
        return alpha << 24 | Math.round(red / solid) << 16 | Math.round(green / solid) << 8 | Math.round(blue / solid);
    }

    private static int solid(Picture picture) {
        int most = 0;
        for (int color : picture.argb) {
            most = Math.max(most, color >>> 24);
        }
        return most;
    }

    /** Whether more than one in eight of the pixels that show at all are half clear. */
    private static boolean hasSoftEdges(Picture picture, int solid) {
        int shown = 0;
        int soft = 0;
        for (int color : picture.argb) {
            int alpha = color >>> 24;
            shown += alpha > 0 ? 1 : 0;
            soft += alpha > 0 && alpha < solid * 3 / 5 ? 1 : 0;
        }
        return soft * 8 > shown;
    }

    /** The sprite files, each read once. */
    static final class Pictures {
        private final Function<String, Optional<Picture>> reader;
        private final Map<String, Optional<Picture>> read = new HashMap<>();

        Pictures(ResourceManager resources) {
            this(name -> read(resources, name));
        }

        Pictures(Function<String, Optional<Picture>> reader) {
            this.reader = reader;
        }

        @Nullable Picture get(String name) {
            return read.computeIfAbsent(name, reader).orElse(null);
        }

        private static Optional<Picture> read(ResourceManager resources, String name) {
            Optional<Resource> resource = resources.getResource(LiteLightsClient.id("textures/particle/" + name + ".png"));
            if (resource.isEmpty()) {
                return Optional.empty();
            }
            try {
                if (resource.get().metadata().getSection(AnimationMetadataSection.TYPE).isPresent()) {
                    return Optional.empty();
                }
                try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
                    return Optional.of(new Picture(image.getPixels(), image.getWidth(), image.getHeight()));
                }
            } catch (IOException | RuntimeException unreadable) {
                LiteLightsClient.LOG.warn("Couldn't read particle sprite {} to draw it at the resource pack's pixel size", name, unreadable);
                return Optional.empty();
            }
        }
    }
}
