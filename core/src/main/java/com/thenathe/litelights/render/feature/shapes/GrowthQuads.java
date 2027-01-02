package com.thenathe.litelights.render.feature.shapes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The faces of a {@link Growth}, with the pictures that are on the loaded models of the blocks they belong to: bark of the
 * same tree, the skin of the same cactus, a mushroom's cap, stone that has come loose. Texels are as large as on the block.
 */
final class GrowthQuads {
    /** How far the thorns of a cactus stand out from it, in blocks. */
    private static final float THORNS = 1.0F / 16.0F;

    private GrowthQuads() {
    }

    /** What is on each side of a block. A side without a picture is left out. */
    static Map<Direction, BakedQuad.MaterialInfo> picturesOf(BlockStateModel model) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(0L), parts);
        Map<Direction, BakedQuad.MaterialInfo> pictures = new EnumMap<>(Direction.class);
        Map<Direction, Float> sizes = new EnumMap<>(Direction.class);
        for (BlockStateModelPart part : parts) {
            addPictures(part.getQuads(null), pictures, sizes);
            for (Direction direction : Direction.values()) {
                addPictures(part.getQuads(direction), pictures, sizes);
            }
        }
        return pictures;
    }

    private static void addPictures(List<BakedQuad> quads, Map<Direction, BakedQuad.MaterialInfo> pictures, Map<Direction, Float> sizes) {
        for (BakedQuad quad : quads) {
            float size = quad.position0().distance(quad.position2());
            if (size > sizes.getOrDefault(quad.direction(), 0.0F)) {
                sizes.put(quad.direction(), size);
                pictures.put(quad.direction(), quad.materialInfo());
            }
        }
    }

    /** A fungus has a cap all around but for its underside. */
    private static Map<Direction, BakedQuad.MaterialInfo> mushroomPictures(BlockState cap) {
        Map<Direction, BakedQuad.MaterialInfo> pictures = picturesOf(cap);
        BakedQuad.MaterialInfo inside = picturesOf(cap.setValue(HugeMushroomBlock.DOWN, false)).get(Direction.DOWN);
        if (inside != null) {
            pictures.put(Direction.DOWN, inside);
        }
        return pictures;
    }

    private static Map<Direction, BakedQuad.MaterialInfo> picturesOf(BlockState state) {
        return picturesOf(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state));
    }

    /**
     * In the space of the block it grows out of. Empty if there is no model to take a picture from. A block with holes in it
     * ({@code isSeenThrough}), as leaves have, doesn't hide what is against it.
     */
    static List<BakedQuad> of(GrowthRules.Placed placed, boolean isSeenThrough) {
        Growth growth = placed.growth();
        if (growth == Growth.COBWEB) {
            return cobweb(placed);
        }
        Map<Direction, BakedQuad.MaterialInfo> pictures = growth == Growth.FUNGUS ? mushroomPictures(placed.looks()) : picturesOf(placed.looks());
        return pictures.size() < Direction.values().length ? List.of() : boxes(placed, pictures, isSeenThrough);
    }

    static List<BakedQuad> boxes(GrowthRules.Placed placed, Map<Direction, BakedQuad.MaterialInfo> pictures, boolean isSeenThrough) {
        Growth growth = placed.growth();
        float margin = growth == Growth.CACTUS_ARM ? THORNS : 0.0F;
        List<BakedQuad> quads = new ArrayList<>();
        for (float[] box : growth.boxes(placed.side(), placed.turn(), placed.variant())) {
            for (Direction face : Direction.values()) {
                if (isSeenThrough || !isHidden(placed, box, face)) {
                    quads.add(face(box, face, placed.side().getUnitVec3f(), pictures.get(pictureSide(growth, placed, face)), margin));
                }
            }
        }
        return quads;
    }

    /** Against the block it grows out of, or the ground. */
    private static boolean isHidden(GrowthRules.Placed placed, float[] box, Direction face) {
        return face == placed.side().getOpposite() && isOnBorder(box, face) || placed.growth() == Growth.ROOT && face == Direction.DOWN && box[1] == 0.0F;
    }

    /**
     * Which side of the block has the picture for a face. The top and bottom of a log are its cut ends, and a tree has none: all
     * that is of wood has bark on every face. The underside of an arm has the skin of the cactus and not its foot.
     */
    private static Direction pictureSide(Growth growth, GrowthRules.Placed placed, Direction face) {
        boolean hasSkin = growth.isWood() && face.getAxis() == Direction.Axis.Y || growth == Growth.CACTUS_ARM && face == Direction.DOWN;
        if (!hasSkin) {
            return face;
        }
        return placed.side().getAxis() == Direction.Axis.Y ? Direction.NORTH : placed.side();
    }

    /** The tops of its boxes that nothing of it stands on, as {x, z, x, z, height} in the space of the block it is in. */
    static List<float[]> tops(GrowthRules.Placed placed) {
        float[][] boxes = placed.growth().boxes(placed.side(), placed.turn(), placed.variant());
        List<float[]> tops = new ArrayList<>();
        for (float[] box : boxes) {
            boolean isCovered = false;
            for (float[] other : boxes) {
                isCovered |= other != box && other[4] > box[4] && other[1] <= box[4] + 1.0E-3F
                    && other[0] < box[3] && other[3] > box[0] && other[2] < box[5] && other[5] > box[2];
            }
            if (!isCovered) {
                tops.add(new float[] {box[0], box[2], box[3], box[5], box[4]});
            }
        }
        return tops;
    }

    /**
     * The game's cobweb once, spun across the corner: its upper edge is against the ceiling, its lower one nearer to the corner,
     * and the ends of its threads are on both walls. It can be seen from both sides.
     */
    private static List<BakedQuad> cobweb(GrowthRules.Placed placed) {
        Map<Direction, BakedQuad.MaterialInfo> pictures = picturesOf(placed.looks());
        if (pictures.isEmpty()) {
            return List.of();
        }
        BakedQuad.MaterialInfo picture = pictures.values().iterator().next();
        Vector3f first = new Vector3f(placed.turn().getUnitVec3f());
        Vector3f second = new Vector3f(placed.turn().getClockWise().getUnitVec3f());
        Vector3f corner = new Vector3f(0.5F, 0.0F, 0.5F).add(first.x() * 0.5F + second.x() * 0.5F, 0.0F, first.z() * 0.5F + second.z() * 0.5F);
        float top = (9 + placed.variant() * 1.5F) / 16.0F;
        float bottom = top * 0.45F;
        Vector3f lower = new Vector3f(corner).add(0.0F, -top, 0.0F);
        Vector3f[] places = {
            new Vector3f(corner).add(new Vector3f(first).mul(-top)), new Vector3f(lower).add(new Vector3f(first).mul(-bottom)),
            new Vector3f(lower).add(new Vector3f(second).mul(-bottom)), new Vector3f(corner).add(new Vector3f(second).mul(-top))
        };
        TextureAtlasSprite sprite = picture.sprite();
        long[] uvs = {UVPair.pack(sprite.getU(0.0F), sprite.getV(0.0F)), UVPair.pack(sprite.getU(0.0F), sprite.getV(1.0F)),
            UVPair.pack(sprite.getU(1.0F), sprite.getV(1.0F)), UVPair.pack(sprite.getU(1.0F), sprite.getV(0.0F))};
        BakedQuad.MaterialInfo material = new BakedQuad.MaterialInfo(sprite, picture.layer(), picture.itemRenderType(), picture.itemGlintRenderType(),
            picture.itemGlintSpecialRenderType(), picture.tintIndex(), Direction.UP, picture.lightEmission());
        return List.of(
            new BakedQuad(places[0], places[1], places[2], places[3], uvs[0], uvs[1], uvs[2], uvs[3], placed.turn(), material),
            new BakedQuad(places[3], places[2], places[1], places[0], uvs[3], uvs[2], uvs[1], uvs[0], placed.turn().getOpposite(), material));
    }

    private static boolean isOnBorder(float[] box, Direction face) {
        int axis = face.getAxis().ordinal();
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box[axis + 3] >= 1.0F : box[axis] <= 0.0F;
    }

    private static BakedQuad face(float[] box, Direction face, Vector3fc offset, BakedQuad.MaterialInfo picture, float margin) {
        Vector3f normal = new Vector3f(face.getUnitVec3f());
        Vector3f down = face.getAxis() == Direction.Axis.Y ? new Vector3f(0.0F, 0.0F, normal.y()) : new Vector3f(0.0F, -1.0F, 0.0F);
        Vector3f right = new Vector3f(normal).cross(down);
        float[][] corners = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        Vector3f[] places = new Vector3f[corners.length];
        float[] us = new float[corners.length];
        float[] vs = new float[corners.length];
        for (int corner = 0; corner < corners.length; corner++) {
            Vector3f place = new Vector3f();
            for (int axis = 0; axis < 3; axis++) {
                float towards = normal.get(axis) + (corners[corner][0] * 2 - 1) * right.get(axis) + (corners[corner][1] * 2 - 1) * down.get(axis);
                place.setComponent(axis, box[towards > 0.0F ? axis + 3 : axis]);
            }
            us[corner] = along(place, right);
            vs[corner] = along(place, down);
            places[corner] = place.add(offset);
        }
        moveIntoPicture(us, margin);
        moveIntoPicture(vs, margin);
        TextureAtlasSprite sprite = picture.sprite();
        long[] uvs = new long[corners.length];
        for (int corner = 0; corner < corners.length; corner++) {
            uvs[corner] = UVPair.pack(sprite.getU(us[corner]), sprite.getV(vs[corner]));
        }
        BakedQuad.MaterialInfo material = new BakedQuad.MaterialInfo(sprite, picture.layer(), picture.itemRenderType(), picture.itemGlintRenderType(),
            picture.itemGlintSpecialRenderType(), picture.tintIndex(), null, picture.lightEmission());
        return new BakedQuad(places[0], places[1], places[2], places[3], uvs[0], uvs[1], uvs[2], uvs[3], face, material);
    }

    /** How far a place is along a direction, from the side of the block where that begins. */
    private static float along(Vector3f place, Vector3f direction) {
        float distance = place.dot(direction);
        return direction.x() + direction.y() + direction.z() > 0.0F ? distance : 1.0F + distance;
    }

    /**
     * An arm goes a little into the cactus, and so past the edge of the picture. The outermost {@code margin} of a picture is left
     * out as well: on a cactus only the thorns are drawn there.
     */
    private static void moveIntoPicture(float[] places, float margin) {
        float least = Math.min(Math.min(places[0], places[1]), Math.min(places[2], places[3]));
        float most = Math.max(Math.max(places[0], places[1]), Math.max(places[2], places[3]));
        float move = least < margin ? margin - least : most > 1.0F - margin ? 1.0F - margin - most : 0.0F;
        for (int corner = 0; corner < places.length; corner++) {
            places[corner] = Math.clamp(places[corner] + move, 0.0F, 1.0F);
        }
    }
}
