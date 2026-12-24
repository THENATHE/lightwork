package com.thenathe.litelights.render.feature.particles;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Texture coordinates of every kind's sprites in the particle atlas. The atlas picks up everything
 * under {@code assets/litelights/textures/particle/}, so no atlas file is needed. Coordinates are
 * looked up again whenever the atlas has been rebuilt (a resource reload).
 *
 * <p>Soft billboards (snow) are trimmed to their sprite's content: their sprites are soft round
 * flakes in the middle of a mostly clear square, and a large flake near the camera drew every
 * clear texel too. The trimmed quad covers the same texels, so it looks the same
 * and asks the GPU for about half the pixels. The trim is read from the image itself, so a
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
     * Per kind id, per frame: u0, u1, v0, v1, then the trimmed quad's half width and half height
     * as shares of the full square's (1 for kinds that aren't trimmed, whose UVs are the sprite's), and
     * how far right of and above the square's middle its own lies, in the same shares.
     */
    private final float[][][] normal = new float[ParticleKind.all().size()][][];
    private final float[][][] hd = new float[ParticleKind.all().size()][][];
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
        int missing = 0;
        boolean groups = true;
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        DropGroupSprites.Pictures singles = new DropGroupSprites.Pictures(resources);
        for (ParticleKind kind : ParticleKind.all()) {
            if (kind.groupSize > 1) {
                normal[kind.id] = resolveGroup(atlas, kind, kind.sprites, kind.member.sprites, singles);
                hd[kind.id] = resolveGroup(atlas, kind, kind.hdSprites, kind.member.hdSprites, singles);
                groups &= normal[kind.id] != null && hd[kind.id] != null;
                continue;
            }
            ResourceManager trimFrom = trimmed(kind) && !trimOff ? resources : null;
            normal[kind.id] = resolve(atlas, kind.sprites, trimFrom);
            hd[kind.id] = resolve(atlas, kind.hdSprites, trimFrom);
            for (String name : kind.sprites) {
                if (atlas.getSprite(LiteLightsClient.id(name)) == atlas.missingSprite()) {
                    missing++;
                }
            }
        }
        for (Decal decal : Decal.values()) {
            decals[decal.ordinal()] = resolve(atlas, decal.spriteNames(), null);
            for (String name : decal.spriteNames()) {
                if (atlas.getSprite(LiteLightsClient.id(name)) == atlas.missingSprite()) {
                    missing++;
                }
            }
        }
        if (missing > 0) {
            LiteLightsClient.LOG.warn("{} particle sprites are missing from the particle atlas", missing);
        }
        DropGroups.setReady(groups);
        ready = true;
        return true;
    }

    /** The sprites of a group's layouts, or null where the atlas has none (DropGroupSprites left them out). */
    private float[][] resolveGroup(TextureAtlas atlas, ParticleKind kind, List<String> names, List<String> members,
                                   DropGroupSprites.Pictures singles) {
        float[][] frames = new float[names.size()][];
        for (int variant = 0; variant < frames.length; variant++) {
            TextureAtlasSprite sprite = atlas.getSprite(LiteLightsClient.id(names.get(variant)));
            DropGroupSprites.Picture picture = DropGroupSprites.compose(kind.layout(variant), members, singles);
            if (sprite == atlas.missingSprite() || picture == null) {
                return null;
            }
            float[] trim = trimmed(kind) && !trimOff ? trimToContent(picture.argb(), picture.width(), picture.height()) : NO_TRIM;
            frames[variant] = frame(sprite, trim);
        }
        return frames;
    }

    /**
     * For tests, which have no atlas: every frame of every kind covers the atlas from 0 to 1 in
     * steps, and trimmed kinds are trimmed to three quarters, so both billboard paths are drawn.
     */
    void useStandInsForTests() {
        for (ParticleKind kind : ParticleKind.all()) {
            normal[kind.id] = standIns(kind.sprites.size(), trimmed(kind));
            hd[kind.id] = standIns(Math.max(1, kind.hdSprites.size()), trimmed(kind));
        }
        for (Decal decal : Decal.values()) {
            decals[decal.ordinal()] = standIns(decal.frames, false);
        }
        DropGroups.setReady(true);
        ready = true;
    }

    /** As above, with the trimmed kinds trimmed to these pictures. */
    void useStandInsForTests(DropGroupSprites.Pictures singles) {
        useStandInsForTests();
        for (ParticleKind kind : ParticleKind.all()) {
            for (int i = 0; trimmed(kind) && i < kind.sprites.size(); i++) {
                DropGroupSprites.Picture picture = kind.groupSize > 1 ? DropGroupSprites.compose(kind.layout(i), kind.member.sprites, singles)
                    : singles.get(kind.sprites.get(i));
                System.arraycopy(trimToContent(picture.argb(), picture.width(), picture.height()), 0, normal[kind.id][i], 4, 4);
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

    /** Each sprite's coordinates; trimmed to its content when {@code trimFrom} is given. */
    private static float[][] resolve(TextureAtlas atlas, List<String> names, ResourceManager trimFrom) {
        float[][] frames = new float[names.size()][];
        for (int i = 0; i < names.size(); i++) {
            TextureAtlasSprite sprite = atlas.getSprite(LiteLightsClient.id(names.get(i)));
            float[] trim = trimFrom == null || sprite == atlas.missingSprite() ? NO_TRIM : readTrim(trimFrom, names.get(i));
            frames[i] = frame(sprite, trim);
        }
        return frames;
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

    /** The trim of one sprite's image, or none if it can't be read. */
    private static float[] readTrim(ResourceManager resources, String name) {
        Optional<Resource> resource = resources.getResource(LiteLightsClient.id("textures/particle/" + name + ".png"));
        if (resource.isEmpty()) {
            return NO_TRIM;
        }
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            int width = image.getWidth();
            int height = image.getHeight();
            int[] argb = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    argb[y * width + x] = image.getPixel(x, y);
                }
            }
            return trimToContent(argb, width, height);
        } catch (IOException | RuntimeException unreadable) {
            LiteLightsClient.LOG.warn("Couldn't read particle sprite {} to trim it; drawing it whole", name, unreadable);
            return NO_TRIM;
        }
    }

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

    float[][] frames(ParticleKind kind, boolean hdStyle) {
        return hdStyle ? hd[kind.id] : normal[kind.id];
    }

    float[][] frames(Decal decal) {
        return decals[decal.ordinal()];
    }
}
