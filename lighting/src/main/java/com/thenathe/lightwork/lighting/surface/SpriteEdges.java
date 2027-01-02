package com.thenathe.lightwork.lighting.surface;

import java.util.Map;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Whether what a whole block shows on one face is known on the next one as well, which is what {@code relief.glsl} needs to
 * follow a groove around the edge between them. The result are bits that go with each sprite.
 */
final class SpriteEdges {
    /** The sprite covers a whole face. */
    static final int WHOLE_FACE = 2;
    /** It is on all four upright sides, the right way up, and ends on one where it starts on the next. */
    static final int UPRIGHT_EDGES = 4;
    /** It is on all six faces, turned as the game turns the textures of plain cubes. */
    static final int ALL_EDGES = 8;

    private static final int CORNERS = 4;
    private static final float CLOSE = 0.02F;

    private SpriteEdges() {
    }

    /** How a texture lies on one face of a block. */
    record Side(Object sprite, boolean isPlain, boolean isMirrored) {
    }

    /** What the parts of a model show on each side, null where that isn't one texture on the whole of it. */
    static @Nullable Side[] sidesOf(Iterable<BlockStateModelPart> parts) {
        var sides = new Side[Direction.values().length];
        var isTaken = new boolean[sides.length];

        for (BlockStateModelPart part : parts) {
            for (Direction direction : Direction.values()) {
                for (BakedQuad quad : part.getQuads(direction)) {
                    int side = direction.ordinal();
                    sides[side] = isTaken[side] ? null : sideOf(direction, quad);
                    isTaken[side] = true;
                }
            }
        }

        return sides;
    }

    private static @Nullable Side sideOf(Direction direction, BakedQuad quad) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        var corners = new float[CORNERS][];

        for (int i = 0; i < CORNERS; i++) {
            var position = quad.position(i);
            long uv = quad.packedUV(i);
            corners[i] = new float[] {
                position.x(), position.y(), position.z(),
                (UVPair.unpackU(uv) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()),
                (UVPair.unpackV(uv) - sprite.getV0()) / (sprite.getV1() - sprite.getV0())
            };
        }

        return side(direction, sprite.contents().name(), corners);
    }

    /** {@code corners} are places in the block and in the sprite, from 0 to 1 each. Null if they aren't those of the whole face. */
    static @Nullable Side side(Direction direction, Object sprite, float[][] corners) {
        boolean isPlain = true;
        boolean isMirrored = true;
        int seen = 0;

        for (float[] corner : corners) {
            float u = switch (direction) {
                case UP, DOWN, SOUTH -> corner[0];
                case NORTH -> 1 - corner[0];
                case WEST -> corner[2];
                case EAST -> 1 - corner[2];
            };
            float v = switch (direction) {
                case UP -> corner[2];
                case DOWN -> 1 - corner[2];
                default -> 1 - corner[1];
            };

            if (!isEnd(u) || !isEnd(v)) {
                return null;
            }

            seen |= 1 << (Math.round(u) * 2 + Math.round(v));
            isPlain &= isClose(corner[3], u) && isClose(corner[4], v);
            isMirrored &= isClose(corner[3], 1 - u) && isClose(corner[4], v);
        }

        return seen == 0b1111 ? new Side(sprite, isPlain, isMirrored) : null;
    }

    private static boolean isEnd(float place) {
        return isClose(place, 0) || isClose(place, 1);
    }

    private static boolean isClose(float a, float b) {
        return Math.abs(a - b) < CLOSE;
    }

    /** The bits that are true of a sprite, as far as these sides go. */
    static int of(Object sprite, @Nullable Side[] sides) {
        int edges = 0;
        boolean isAround = true;
        boolean isMirroredAround = true;
        boolean isEverywhere = true;

        for (Direction direction : Direction.values()) {
            Side side = sides[direction.ordinal()];
            boolean isHere = side != null && side.sprite.equals(sprite);
            edges |= isHere ? WHOLE_FACE : 0;
            isEverywhere &= isHere && side.isPlain;

            if (direction.getAxis().isHorizontal()) {
                isAround &= isHere && side.isPlain;
                isMirroredAround &= isHere && side.isMirrored;
            }
        }

        return edges | (isAround || isMirroredAround ? UPRIGHT_EDGES : 0) | (isEverywhere ? ALL_EDGES : 0);
    }

    /**
     * Adds what a model shows, given by its sides in each of its random variants, of which every one has to agree. A sprite of
     * more than one block has what is true of any of them: boards are also the bottom of a crafting table.
     */
    static void add(Map<Identifier, Integer> edges, Iterable<@Nullable Side[]> variants) {
        for (@Nullable Side[] sides : variants) {
            for (Side side : sides) {
                if (side == null) {
                    continue;
                }

                int common = ~0;

                for (@Nullable Side[] variant : variants) {
                    common &= of(side.sprite, variant);
                }

                edges.merge((Identifier) side.sprite, common, (a, b) -> a | b);
            }
        }
    }
}
