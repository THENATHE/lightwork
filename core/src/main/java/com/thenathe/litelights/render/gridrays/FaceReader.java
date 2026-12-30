package com.thenathe.litelights.render.gridrays;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Turns the faces a model draws into those that rays are tested against, with the holes of their textures. One that is
 * translucent, or shows nothing but holes, lets all light through and is left out. Not for two threads at once.
 */
final class FaceReader {
    private final KindTables tables;
    private final boolean readsLoaded;
    private final Map<Identifier, Optional<KindTables.Alpha>> alphaBySprite = new HashMap<>();
    private final Map<Identifier, Integer> maskBySprite = new HashMap<>();

    /**
     * The masks of the textures go into {@code tables}. With {@code readsLoaded} a texture that has no file of its own, as
     * those another mod cuts out of a larger one, is read from what the game has loaded.
     */
    FaceReader(KindTables tables, boolean readsLoaded) {
        this.tables = tables;
        this.readsLoaded = readsLoaded;
    }

    void add(List<BakedQuad> quads, List<KindTables.Face> faces) {
        for (BakedQuad quad : quads) {
            if (quad.materialInfo().layer().translucent()) {
                continue;
            }
            TextureAtlasSprite sprite = quad.materialInfo().sprite();
            add(position(quad.position(0)), position(quad.position(1)), position(quad.position(3)), sprite,
                texel(sprite, quad.packedUV(0)), texel(sprite, quad.packedUV(1)), texel(sprite, quad.packedUV(3)), faces);
        }
    }

    /** The same for a face as it is handed to a renderer. */
    void add(QuadView quad, TextureAtlasSprite sprite, List<KindTables.Face> faces) {
        if (quad.chunkLayer() != null && quad.chunkLayer().translucent()) {
            return;
        }
        add(position(quad, 0), position(quad, 1), position(quad, 3), sprite,
            texel(sprite, quad.u(0), quad.v(0)), texel(sprite, quad.u(1), quad.v(1)), texel(sprite, quad.u(3), quad.v(3)), faces);
    }

    /** By three corners of the face, the second and third being beside the first, and where each is in the texture. */
    private void add(float[] corner, float[] beside, float[] otherBeside, TextureAtlasSprite sprite,
                     float[] texel, float[] texelBeside, float[] texelOtherBeside, List<KindTables.Face> faces) {
        float[] texelAlongU = minus(texelBeside, texel);
        float[] texelAlongV = minus(texelOtherBeside, texel);
        KindTables.Alpha alpha = alphaOf(sprite);
        KindTables.Cover cover = alpha == null ? KindTables.Cover.ALL : KindTables.cover(alpha, texel, texelAlongU, texelAlongV);
        if (cover == KindTables.Cover.NONE) {
            return;
        }
        int mask = cover == KindTables.Cover.ALL ? 0 : maskBySprite.computeIfAbsent(sprite.contents().name(), name -> tables.mask(alpha));
        faces.add(new KindTables.Face(corner, minus(beside, corner), minus(otherBeside, corner), texel, texelAlongU, texelAlongV, mask));
    }

    private static float[] position(Vector3fc position) {
        return new float[] {position.x(), position.y(), position.z()};
    }

    private static float[] position(QuadView quad, int corner) {
        return new float[] {quad.x(corner), quad.y(corner), quad.z(corner)};
    }

    private static float[] minus(float[] a, float[] b) {
        float[] difference = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            difference[i] = a[i] - b[i];
        }
        return difference;
    }

    /** A corner's place in its texture, in texels of the first frame. */
    private static float[] texel(TextureAtlasSprite sprite, long packedUv) {
        return texel(sprite, UVPair.unpackU(packedUv), UVPair.unpackV(packedUv));
    }

    private static float[] texel(TextureAtlasSprite sprite, float atlasU, float atlasV) {
        SpriteContents contents = sprite.contents();
        float u = (atlasU - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
        float v = (atlasV - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
        return new float[] {u * contents.width(), v * contents.height()};
    }

    /** Null for a texture that can't be read, which then counts as having no holes. */
    private KindTables.@Nullable Alpha alphaOf(TextureAtlasSprite sprite) {
        return alphaBySprite.computeIfAbsent(sprite.contents().name(), name -> {
            KindTables.Alpha alpha = readAlpha(sprite.contents());
            return Optional.ofNullable(alpha == null && readsLoaded ? loadedAlpha(sprite.contents()) : alpha);
        }).orElse(null);
    }

    private static KindTables.@Nullable Alpha loadedAlpha(SpriteContents contents) {
        try {
            boolean[] opaque = new boolean[contents.width() * contents.height()];
            for (int texel = 0; texel < opaque.length; texel++) {
                opaque[texel] = !contents.isTransparent(0, texel % contents.width(), texel / contents.width());
            }
            return new KindTables.Alpha(contents.width(), contents.height(), opaque);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static KindTables.@Nullable Alpha readAlpha(SpriteContents contents) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
            .getResource(contents.name().withPath(path -> "textures/" + path + ".png"));
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            int width = contents.width();
            int height = contents.height();
            // an animated texture has its frames below each other, and the first is as good as any
            if (image.getWidth() < width || image.getHeight() < height) {
                return null;
            }
            int[] pixels = image.getPixelsABGR();
            boolean[] opaque = new boolean[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    opaque[x + y * width] = (pixels[x + y * image.getWidth()] >>> 24) >= 128;
                }
            }
            return new KindTables.Alpha(width, height, opaque);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }
}
