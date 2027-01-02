package com.thenathe.litelights.render.feature.shapes;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Gives a flat, cut-out quad of a loaded model a thickness: the walls along the edges of its picture, and the quad itself
 * where they end. Everything keeps the quad's own sprite and tint, so it follows the resource packs and animations.
 */
final class SheetQuads {
    /**
     * The most walls a sheet gets. A finer picture is taken at half its resolution until it needs no more, but never one with the
     * game's own size of texels: walls that don't follow the picture leave gaps.
     */
    static final int MOST_WALLS = 160;
    private static final int CORNERS = 4;
    private static final float PIXELS = 16.0F;
    /**
     * Walls stand this far inside the texels they belong to, in texels. On the screen the picture may be cut out a little off its
     * texels' edges, and a wall right on such an edge leaves specks of light from close by.
     */
    private static final float TUCKED_IN = 0.02F;

    private SheetQuads() {
    }

    /** {@code joints} are the ends of what goes on in the next block, if that has the same picture in the same place. */
    record Walls(List<BakedQuad> always, List<BakedQuad> joints) {
        int size() {
            return always.size() + joints.size();
        }

        List<BakedQuad> all() {
            List<BakedQuad> all = new ArrayList<>(always);
            all.addAll(joints);
            return all;
        }
    }

    /** The unit vector a quad looks along, by the order of its corners. */
    static Vector3f normalOf(BakedQuad quad) {
        Vector3f start = new Vector3f(quad.position(0));
        return new Vector3f(quad.position(1)).sub(start).cross(new Vector3f(quad.position(3)).sub(start)).normalize();
    }

    static BakedQuad moved(BakedQuad quad, Vector3fc offset) {
        return new BakedQuad(new Vector3f(quad.position0()).add(offset), new Vector3f(quad.position1()).add(offset),
            new Vector3f(quad.position2()).add(offset), new Vector3f(quad.position3()).add(offset),
            quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(), quad.materialInfo());
    }

    /** The picture of a quad's sprite, as far as {@link TexelMasks} can read it. */
    static @Nullable TexelMask maskOf(BakedQuad quad) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        return TexelMasks.ofSprite(sprite.contents().name(), sprite.contents().width(), sprite.contents().height());
    }

    /**
     * The walls between two planes parallel to the quad, {@code top} and {@code bottom} in blocks along its normal. Null if
     * the picture isn't laid on it texel by texel.
     */
    static @Nullable List<BakedQuad> walls(BakedQuad quad, TexelMask mask, float top, float bottom) {
        Walls walls = splitWalls(quad, mask, top, bottom, false);
        return walls == null ? null : walls.all();
    }

    /**
     * The same, with those apart that aren't needed beside a block with the same picture. What {@code isLying} on a block has the
     * foot of its walls right at the edges of its texels, where its shadow starts: any further in, a line of light shows between them.
     */
    static @Nullable Walls splitWalls(BakedQuad quad, TexelMask mask, float top, float bottom, boolean isLying) {
        Vector3f normal = normalOf(quad);
        Walls walls = walls(quad, mask, normal, top, bottom, isLying);
        TexelMask used = mask;
        while (walls != null && walls.size() > MOST_WALLS && used.width() > PIXELS && used.halved() != used) {
            used = used.halved();
            Walls fewer = walls(quad, used, normal, top, bottom, isLying);
            if (fewer == null) {
                break;
            }
            walls = fewer;
        }
        return walls;
    }

    private static @Nullable Walls walls(BakedQuad quad, TexelMask mask, Vector3f normal, float top, float bottom, boolean isLying) {
        TexelFace face = faceOf(quad, mask, normal);
        if (face.isUneven() || !face.hasAny()) {
            return null;
        }
        Walls walls = new Walls(new ArrayList<>(), new ArrayList<>());
        Vector3f up = new Vector3f(normal).mul(top * PIXELS);
        Vector3f down = new Vector3f(normal).mul(bottom * PIXELS);
        float footIn = isLying ? 0.0F : TUCKED_IN;
        TexelFace.CornerOutput always = new QuadWriter(quad, walls.always());
        TexelFace.CornerOutput joints = new QuadWriter(quad, walls.joints());
        face.forEachWall((column, row) -> !face.goesOnInNextBlock(column, row), wall -> writeWall(face, wall, up, down, footIn, always));
        face.forEachWall(face::goesOnInNextBlock, wall -> {
            if (face.isAtEdge(wall)) {
                writeWall(face, wall, up, down, footIn, joints);
            }
        });
        return walls;
    }

    private static void writeWall(TexelFace face, TexelFace.Wall wall, Vector3f up, Vector3f down, float footIn, TexelFace.CornerOutput output) {
        Vector3f from = face.placeInside(wall, false, TUCKED_IN);
        Vector3f to = face.placeInside(wall, true, TUCKED_IN);
        Vector3f footFrom = face.placeInside(wall, false, footIn);
        Vector3f footTo = face.placeInside(wall, true, footIn);
        face.write(wall, from.add(up), to.add(up), footFrom.add(down), footTo.add(down), output);
    }

    /** Only the drawn texels of a quad, each row in as few pieces as it takes, moved by {@code offset} blocks along its normal. */
    static List<BakedQuad> drawnTexels(BakedQuad quad, TexelMask mask, float offset) {
        Vector3f normal = normalOf(quad);
        TexelFace face = faceOf(quad, mask, normal);
        List<BakedQuad> pieces = new ArrayList<>();
        if (face.isUneven()) {
            return pieces;
        }
        Vector3f up = new Vector3f(normal).mul(offset * PIXELS);
        QuadWriter writer = new QuadWriter(quad, pieces);
        for (int row = 0; row < face.down(); row++) {
            int from = -1;
            for (int column = 0; column <= face.across(); column++) {
                boolean isDrawn = face.isDrawn(column, row);
                if (isDrawn && from < 0) {
                    from = column;
                } else if (!isDrawn && from >= 0) {
                    float[][] corners = {{from, row}, {column, row}, {column, row + 1}, {from, row + 1}};
                    for (float[] corner : corners) {
                        writer.corner(face.place(corner[0], corner[1]).add(up), face.u(corner[0], corner[1]), face.v(corner[0], corner[1]), normal);
                    }
                    from = -1;
                }
            }
        }
        return pieces;
    }

    private static TexelFace faceOf(BakedQuad quad, TexelMask mask, Vector3f normal) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        Vector3f[] places = new Vector3f[CORNERS];
        float[] us = new float[CORNERS];
        float[] vs = new float[CORNERS];
        for (int corner = 0; corner < CORNERS; corner++) {
            places[corner] = new Vector3f(quad.position(corner)).mul(PIXELS);
            us[corner] = (UVPair.unpackU(quad.packedUV(corner)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
            vs[corner] = (UVPair.unpackV(quad.packedUV(corner)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
        }
        return new TexelFace(places, us, vs, normal, mask);
    }

    /** Makes a quad of every four corners. */
    private static final class QuadWriter implements TexelFace.CornerOutput {
        private final BakedQuad.MaterialInfo material;
        private final TextureAtlasSprite sprite;
        private final List<BakedQuad> output;
        private final Vector3f[] places = new Vector3f[CORNERS];
        private final long[] uvs = new long[CORNERS];
        private int count;

        QuadWriter(BakedQuad source, List<BakedQuad> output) {
            BakedQuad.MaterialInfo info = source.materialInfo();
            this.output = output;
            sprite = info.sprite();
            // plants and ladders are lit as if they looked up, which would leave all of their sides the same
            material = new BakedQuad.MaterialInfo(sprite, info.layer(), info.itemRenderType(), info.itemGlintRenderType(),
                info.itemGlintSpecialRenderType(), info.tintIndex(), null, info.lightEmission());
        }

        @Override
        public void corner(Vector3f position, float u, float v, Vector3fc normal) {
            places[count] = new Vector3f(position).div(PIXELS);
            uvs[count] = UVPair.pack(sprite.getU(u), sprite.getV(v));
            count++;
            if (count == CORNERS) {
                count = 0;
                Direction direction = Direction.getApproximateNearest(normal.x(), normal.y(), normal.z());
                output.add(new BakedQuad(places[0], places[1], places[2], places[3], uvs[0], uvs[1], uvs[2], uvs[3], direction, material));
            }
        }
    }
}
