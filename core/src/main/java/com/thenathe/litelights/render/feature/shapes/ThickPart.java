package com.thenathe.litelights.render.feature.shapes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The part of a block's model that is made of flat pictures, with a thickness. A picture close to one side of the block, such
 * as a ladder's, lies on that side and gets thicker towards the room. One in the middle, as of sugar cane, gets thicker both ways.
 */
public final class ThickPart implements BlockStateModelPart {
    /** A picture as far away from the side of the block as this lies on it, in blocks. */
    private static final float ON_THE_SIDE = 1.1F / 16.0F;
    /** The back of what lies on a block stays this far away from it. */
    private static final float GAP = 0.05F / 16.0F;
    /** Pictures that cross each other end this much apart, so that their ends aren't in the same place. */
    private static final float APART = 0.01F / 16.0F;
    private static final float SAME = 1.0e-4F;
    /** What rays for shadows look at in one block: both sides of each picture and the largest walls. */
    private static final int MOST_SHADOW_FACES = 32;

    private final BlockStateModelPart flat;
    private final List<BakedQuad> quads = new ArrayList<>();
    /** Walls on a side of the block, which nobody sees when the block beside it goes on there. */
    private final Map<Direction, List<BakedQuad>> onSides = new EnumMap<>(Direction.class);
    private final List<BakedQuad> shadowFaces;

    private ThickPart(BlockStateModelPart flat, List<BakedQuad> surfaces, List<BakedQuad> walls) {
        this.flat = flat;
        quads.addAll(surfaces);
        for (BakedQuad wall : walls) {
            Direction side = sideWith(wall);
            if (side == null) {
                quads.add(wall);
            } else {
                onSides.computeIfAbsent(side, direction -> new ArrayList<>()).add(wall);
            }
        }
        List<BakedQuad> largest = new ArrayList<>(walls);
        largest.sort(Comparator.comparingDouble(ThickPart::area).reversed());
        shadowFaces = new ArrayList<>(surfaces);
        shadowFaces.addAll(largest.subList(0, Math.clamp(MOST_SHADOW_FACES - surfaces.size(), 0, largest.size())));
    }

    /**
     * Null if there is something else than flat pictures seen from both sides in the part. Then a resource pack or mod has a
     * shape of its own there, and that stays.
     */
    static @Nullable ThickPart of(BlockStateModelPart part, float thickness) {
        List<BakedQuad> all = new ArrayList<>(part.getQuads(null));
        for (Direction direction : Direction.values()) {
            all.addAll(part.getQuads(direction));
        }
        List<BakedQuad> surfaces = new ArrayList<>();
        List<BakedQuad> walls = new ArrayList<>();
        int sheets = 0;
        while (!all.isEmpty()) {
            BakedQuad front = all.removeLast();
            BakedQuad back = all.stream().filter(quad -> isBackOf(front, quad)).findFirst().orElse(null);
            if (back == null) {
                return null;
            }
            all.remove(back);
            if (!addSheet(front, back, thickness, sheets * APART, surfaces, walls)) {
                return null;
            }
            sheets++;
        }
        return sheets == 0 ? null : new ThickPart(part, surfaces, walls);
    }

    private static boolean isBackOf(BakedQuad front, BakedQuad other) {
        if (front.materialInfo().sprite() != other.materialInfo().sprite() || SheetQuads.normalOf(front).dot(SheetQuads.normalOf(other)) > -0.99F) {
            return false;
        }
        for (int corner = 0; corner < BakedQuad.VERTEX_COUNT; corner++) {
            Vector3fc place = front.position(corner);
            boolean isThere = false;
            for (int otherCorner = 0; otherCorner < BakedQuad.VERTEX_COUNT; otherCorner++) {
                isThere |= place.distance(other.position(otherCorner)) < SAME;
            }
            if (!isThere) {
                return false;
            }
        }
        return true;
    }

    private static boolean addSheet(BakedQuad first, BakedQuad second, float thickness, float apart, List<BakedQuad> surfaces, List<BakedQuad> walls) {
        TexelMask mask = SheetQuads.maskOf(first);
        if (mask == null) {
            return false;
        }
        float behindFirst = distanceToSide(first);
        float behindSecond = distanceToSide(second);
        boolean isFirstInFront = behindFirst <= behindSecond;
        BakedQuad front = isFirstInFront ? first : second;
        BakedQuad back = isFirstInFront ? second : first;
        float behind = Math.min(behindFirst, behindSecond);
        float top;
        float bottom;
        if (behind <= ON_THE_SIDE) {
            top = Math.max(thickness - behind, 0.0F);
            bottom = GAP - behind;
        } else {
            top = thickness / 2.0F;
            bottom = -thickness / 2.0F;
        }
        List<BakedQuad> sheetWalls = SheetQuads.walls(front, mask, top, bottom);
        if (sheetWalls == null) {
            return false;
        }
        Vector3f normal = SheetQuads.normalOf(front);
        surfaces.add(SheetQuads.moved(front, new Vector3f(normal).mul(top)));
        surfaces.add(SheetQuads.moved(back, new Vector3f(normal).mul(bottom)));
        for (BakedQuad wall : sheetWalls) {
            walls.add(SheetQuads.moved(wall, SheetQuads.normalOf(wall).mul(-apart)));
        }
        return true;
    }

    /** How far it is from a quad to the side of the block behind it. A slope counts as lying on what is below it. */
    private static float distanceToSide(BakedQuad quad) {
        Vector3f normal = SheetQuads.normalOf(quad);
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(normal.get(axis)) > 0.99F) {
                float place = quad.position0().get(axis);
                float distance = normal.get(axis) > 0.0F ? place : 1.0F - place;
                return distance < -SAME ? Float.MAX_VALUE : distance;
            }
        }
        boolean isSlope = Math.abs(normal.y()) > 0.5F;
        return isSlope && normal.y() > 0.0F ? 1.0F / 16.0F * normal.y() : Float.MAX_VALUE;
    }

    private static @Nullable Direction sideWith(BakedQuad wall) {
        Vector3f normal = SheetQuads.normalOf(wall);
        Direction direction = wall.direction();
        if (normal.dot(new Vector3f(direction.getUnitVec3f())) < 0.99F) {
            return null;
        }
        int axis = direction.getAxis().ordinal();
        float side = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
        return Math.abs(wall.position0().get(axis) - side) < SAME * 10.0F ? direction : null;
    }

    private static double area(BakedQuad quad) {
        Vector3f start = new Vector3f(quad.position0());
        return new Vector3f(quad.position1()).sub(start).cross(new Vector3f(quad.position3()).sub(start)).length();
    }

    /** Fewer faces than there are, which have nearly the same shadow. */
    public List<BakedQuad> shadowFaces() {
        return shadowFaces;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable Direction direction) {
        return direction == null ? quads : onSides.getOrDefault(direction, List.of());
    }

    @Override
    public boolean useAmbientOcclusion() {
        return flat.useAmbientOcclusion();
    }

    @Override
    public Material.Baked particleMaterial() {
        return flat.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return flat.materialFlags();
    }
}
