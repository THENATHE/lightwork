package com.thenathe.litelights.render.feature.water.splash;

import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.feature.particles.ParticleGrid;
import com.thenathe.litelights.render.feature.particles.SizedSprites;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/**
 * The splash, foam and mist textures (assets/litelights/textures/particle/, drawn by
 * tools/draw_water_particles.py). The particle atlas stitches every texture in that folder, so no
 * particle types are registered; the sprites are looked up by name and cached until the atlas is
 * rebuilt.
 *
 * <p>All of them are drawn in pixels of the packs' size ({@link ParticleGrid}). The ones that grow or
 * come in many sizes have a picture for each number of pixels across; the Advanced splash's two keep
 * their size and have one picture of each frame, with pixels of a sixteenth of a block wherever the
 * water has whole texels for them.
 */
public final class WaterParticleSprites {
    public enum Set {
        DROPLET("splash_droplet", 4, 0.0f),
        RING("splash_ring", 4, 0.0f),
        RIPPLE("splash_ripple", 2, 0.0f),
        FOAM("water_foam", 3, 0.0f),
        MIST("water_mist", 3, 0.0f),
        /** The Advanced splash's square ring: one frame per two pixels of reach, 88 x 88. */
        SQUARE_RING("splash_square", 20, 5.5f),
        /** The Advanced splash's rising water: one frame per height, 48 x 48, standing on the bottom row. */
        CROWN("splash_crown", 12, 3.0f);

        private final String name;
        private final int frames;
        /** The side of a set that keeps one size, in blocks; 0 for the others. */
        private final float blocks;

        Set(String name, int frames, float blocks) {
            this.name = name;
            this.frames = frames;
            this.blocks = blocks;
        }

        public List<String> spriteNames() {
            return IntStream.range(0, frames).mapToObj(frame -> name + "_" + frame).toList();
        }

        /**
         * How many pixels across the sprites of a set that keeps its size are drawn, on water with
         * this many texels to a block, given how many the file has: those, if each covers whole
         * texels, and otherwise a pixel to a texel, or to two or more past {@link #FINEST_STEPPED}.
         */
        public int across(int filePixels, int waterTexels) {
            int inBlock = Math.round(filePixels / blocks);
            if (inBlock > 0 && waterTexels % inBlock == 0) {
                return filePixels;
            }
            return Math.max(1, Math.round(blocks * waterTexels / Math.ceilDiv(waterTexels, FINEST_STEPPED)));
        }

        public boolean keepsItsSize() {
            return blocks > 0.0f;
        }
    }

    private static final int FINEST_STEPPED = 32;
    private static final Map<Set, TextureAtlasSprite[]> CACHE = new EnumMap<>(Set.class);
    private static final Map<Set, TextureAtlasSprite[][]> SIZED = new EnumMap<>(Set.class);

    private WaterParticleSprites() {
    }

    /** The frames of a set, first to last, of one that keeps its size in the packs' pixels. */
    public static TextureAtlasSprite[] frames(Set set) {
        TextureAtlasSprite[] frames = CACHE.get(set);
        if (frames == null) {
            frames = new TextureAtlasSprite[set.frames];
            for (int i = 0; i < set.frames; i++) {
                String name = set.name + "_" + i;
                frames[i] = set.keepsItsSize() ? find(SizedSprites.steppedId(name), name) : find(LiteLightsClient.id(name), name);
            }
            CACHE.put(set, frames);
        }
        return frames;
    }

    /** Half the side to draw a frame of a set that keeps its size at, in blocks: whole pixels of whole texels. */
    static float halfSide(Set set, TextureAtlasSprite frame) {
        int texels = ParticleGrid.current().waterTexels();
        int across = frame.contents().width();
        int texelsPerPixel = Math.max(1, Math.round(set.blocks * texels / across));
        return across * texelsPerPixel * 0.5f / texels;
    }

    /** The frame for a point in a particle's life, with this many pixels across. */
    static TextureAtlasSprite at(Set set, float progress, int across) {
        int frame = Math.clamp((int) (progress * set.frames), 0, set.frames - 1);
        TextureAtlasSprite[][] sized = SIZED.computeIfAbsent(set, any -> new TextureAtlasSprite[any.frames][ParticleGrid.MOST_ACROSS + 1]);
        TextureAtlasSprite sprite = sized[frame][across];
        if (sprite == null) {
            String name = set.name + "_" + frame;
            sprite = find(SizedSprites.id(name, across), name);
            sized[frame][across] = sprite;
        }
        return sprite;
    }

    /** The sprite with this id or, where a pack's own sprite was one no picture could be made of, that sprite. */
    private static TextureAtlasSprite find(Identifier id, String name) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES);
        TextureAtlasSprite sprite = atlas.getSprite(id);
        return sprite == atlas.missingSprite() ? atlas.getSprite(LiteLightsClient.id(name)) : sprite;
    }

    /** The particle atlas was rebuilt: its sprites are new objects. */
    public static void forget() {
        CACHE.clear();
        SIZED.clear();
    }
}
