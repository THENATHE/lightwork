package com.thenathe.litelights.render.feature.particles;

import com.thenathe.litelights.LiteLightsClient;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * Texture coordinates of every kind's sprites in the particle atlas. The atlas picks up everything
 * under {@code assets/litelights/textures/particle/}, so no atlas file is needed. Coordinates are
 * looked up again whenever the atlas has been rebuilt (a resource reload).
 *
 * <p>Soft billboards (snow) are trimmed to their sprite's content: their sprites are soft round
 * flakes in the middle of a mostly clear square, and a large flake near the camera drew every
 * clear texel too. The trimmed quad covers the same texels, so it looks the same
 * and asks the GPU for about half the pixels. The trim is read from the picture itself, so a
 * resource pack's own sprites are trimmed to theirs.
 */
final class ParticleSprites {
    /** Fire's decals, which lie on block faces and aren't particle kinds: a sprite name and its frames. */
    enum Decal {
        BURN_MARK("scorch", 2),
        EMBER_VEIN("ember_vein", 4);

        final String name;
        final int frames;

        Decal(String name, int frames) {
            this.name = name;
            this.frames = frames;
        }

        List<String> spriteNames() {
            return IntStream.range(0, frames).mapToObj(frame -> name + "_" + frame).toList();
        }
    }

    /**
     * Per kind id, per picture (ParticleGrid), per frame: u0, u1, v0, v1, then the trimmed quad's half width and half height
     * as shares of the full square's (1 for kinds that aren't trimmed, whose UVs are the sprite's), and
     * how far right of and above the square's middle its own lies, in the same shares.
     */
    private final float[][][][] kinds = new float[ParticleKind.all().size()][][][];
    private final float[][][] decals = new float[Decal.values().length][][];
    private boolean ready;
    /** QA only: draw every sprite whole, to time what the trim saves. */
    boolean trimOff;

    /** The particle atlas was stitched again: every sprite moved, so the coordinates are read anew. */
    void forget() {
        ready = false;
    }

    /** Reads the sprite coordinates if the atlas changed since; returns whether sprites are usable. */
    boolean refresh() {
        if (ready) {
            return true;
        }
        TextureAtlas atlas;
        try {
            atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES);
        } catch (RuntimeException notYet) {
            return false;
        }
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        ParticleGrid grid = ParticleGrid.current();
        SizedSprites.Pictures files = new SizedSprites.Pictures(resources);
        int missing = 0;
        boolean groups = true;
        for (ParticleKind kind : ParticleKind.all()) {
            if (kind.groupSize == 1) {
                for (String name : kind.sprites) {
                    if (atlas.getSprite(LiteLightsClient.id(name)) == atlas.missingSprite()) {
                        missing++;
                    }
                }
            }
            kinds[kind.id] = new float[grid.pictures(kind)][kind.sprites.size()][];
            for (int size = 0; size < kinds[kind.id].length; size++) {
                for (int frame = 0; frame < kind.sprites.size(); frame++) {
                    float[] place = resolve(atlas, grid, kind, size, frame, files);
                    groups &= place != null;
                    kinds[kind.id][size][frame] = place;
                }
            }
        }
        int decalAcross = SizedSprites.decalAcross(grid);
        for (Decal decal : Decal.values()) {
            List<String> names = decal.spriteNames();
            float[][] frames = new float[names.size()][];
            for (int frame = 0; frame < frames.length; frame++) {
                TextureAtlasSprite whole = atlas.getSprite(LiteLightsClient.id(names.get(frame)));
                missing += whole == atlas.missingSprite() ? 1 : 0;
                TextureAtlasSprite sized = atlas.getSprite(SizedSprites.id(names.get(frame), decalAcross));
                frames[frame] = frame(sized == atlas.missingSprite() ? whole : sized, NO_TRIM);
            }
            decals[decal.ordinal()] = frames;
        }
        if (missing > 0) {
            LiteLightsClient.LOG.warn("{} particle sprites are missing from the particle atlas", missing);
        }
        DropGroups.setReady(groups);
        ready = true;
        return true;
    }

    /**
     * Where the atlas has one of a kind's pictures. A single particle whose sprite none was made of (an
     * animated one) shows the sprite itself; a group without its picture has none, which is null.
     */
    private float @Nullable [] resolve(TextureAtlas atlas, ParticleGrid grid, ParticleKind kind, int size, int frame, SizedSprites.Pictures files) {
        TextureAtlasSprite sprite = atlas.getSprite(SizedSprites.id(kind, size, frame));
        if (sprite == atlas.missingSprite()) {
            return kind.groupSize > 1 ? null : frame(atlas.getSprite(LiteLightsClient.id(kind.sprites.get(frame))), NO_TRIM);
        }
        SizedSprites.Picture picture = trimmed(kind) && !trimOff ? SizedSprites.picture(grid, kind, size, frame, files) : null;
        return frame(sprite, picture == null ? NO_TRIM : trimToContent(picture.argb(), picture.width(), picture.height()));
    }

    /**
     * For tests, which have no atlas: every frame of every kind covers the atlas from 0 to 1 in
     * steps, and trimmed kinds are trimmed to three quarters, so both billboard paths are drawn.
     */
    void useStandInsForTests() {
        for (ParticleKind kind : ParticleKind.all()) {
            kinds[kind.id] = new float[ParticleGrid.current().pictures(kind)][][];
            Arrays.fill(kinds[kind.id], standIns(kind.sprites.size(), trimmed(kind)));
        }
        for (Decal decal : Decal.values()) {
            decals[decal.ordinal()] = standIns(decal.frames, false);
        }
        DropGroups.setReady(true);
        ready = true;
    }

    /** As above, with the trimmed kinds trimmed to these pictures. */
    void useStandInsForTests(SizedSprites.Pictures files) {
        useStandInsForTests();
        ParticleGrid grid = ParticleGrid.current();
        for (ParticleKind kind : ParticleKind.all()) {
            if (!trimmed(kind)) {
                continue;
            }
            for (int size = 0; size < kinds[kind.id].length; size++) {
                kinds[kind.id][size] = standIns(kind.sprites.size(), true);
                for (int frame = 0; frame < kind.sprites.size(); frame++) {
                    SizedSprites.Picture picture = SizedSprites.picture(grid, kind, size, frame, files);
                    System.arraycopy(trimToContent(picture.argb(), picture.width(), picture.height()), 0, kinds[kind.id][size][frame], 4, 4);
                }
            }
        }
    }

    private static float[][] standIns(int count, boolean trim) {
        float[][] frames = new float[count][];
        float share = trim ? 0.75f : 1.0f;
        for (int i = 0; i < count; i++) {
            frames[i] = new float[] {i / (float) count, (i + 1) / (float) count, 0.0f, 1.0f, share, share, 0.0f, 0.0f};
        }
        return frames;
    }

    /** Soft billboards are the see-through sprites worth trimming; everything else is drawn whole. */
    static boolean trimmed(ParticleKind kind) {
        return kind.layer == ParticleKind.Layer.SOFT && kind.shape == ParticleKind.Shape.BILLBOARD;
    }

    private static float[] frame(TextureAtlasSprite sprite, float[] trim) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        float halfU = (u1 - u0) * 0.5f;
        float halfV = (v1 - v0) * 0.5f;
        float middleU = (u0 + u1) * 0.5f + halfU * trim[2];
        float middleV = (v0 + v1) * 0.5f - halfV * trim[3];
        return new float[] {middleU - halfU * trim[0], middleU + halfU * trim[0], middleV - halfV * trim[1], middleV + halfV * trim[1],
            trim[0], trim[1], trim[2], trim[3]};
    }

    private static final float[] NO_TRIM = {1.0f, 1.0f, 0.0f, 0.0f};

    /**
     * The smallest quad that still holds every texel that isn't fully clear, in whole texels so the
     * trimmed quad maps exactly the same ones: its half width and half height as shares of the square's,
     * and how far right of and above the square's middle its own lies. A fully clear sprite stays whole.
     */
    static float[] trimToContent(int[] argb, int width, int height) {
        int minX = width;
        int maxX = -1;
        int minY = height;
        int maxY = -1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if ((argb[y * width + x] >>> 24) != 0) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < 0) {
            return NO_TRIM;
        }
        return new float[] {(maxX + 1 - minX) / (float) width, (maxY + 1 - minY) / (float) height,
            (minX + maxX + 1 - width) / (float) width, (height - minY - maxY - 1) / (float) height};
    }

    /** A kind's frames at one of the sizes the ParticleGrid has pictures for. */
    float[][] frames(ParticleKind kind, int picture) {
        return kinds[kind.id][picture];
    }

    float[][] frames(Decal decal) {
        return decals[decal.ordinal()];
    }
}
