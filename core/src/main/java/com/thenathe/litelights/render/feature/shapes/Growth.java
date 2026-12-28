package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.RenderSettings;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Small things that grow out of a block, or lie on it, in the air beside it. They are only drawn: nothing can be hit, climbed or
 * bumped into, and no block is there.
 */
public enum Growth {
    /** An arm as a saguaro has them: out of the side and then up. */
    CACTUS_ARM(Place.BESIDE, true, new float[][][] {
        {{-1, 4, 5, 5, 9, 11}, {5, 4, 5, 11, 16, 11}},
        {{-1, 2, 5, 5, 7, 11}, {5, 2, 5, 11, 12, 11}},
        {{-1, 6, 6, 4, 10, 10}, {4, 6, 5.5F, 9, 15, 10.5F}},
    }),
    /** A short branch with a twig on it. */
    BRANCH(Place.BESIDE, true, new float[][][] {
        {{0, 6, 6.5F, 8, 9, 9.5F}, {5, 9, 7, 7, 13, 9}},
        {{0, 9, 6, 10, 12, 9}, {7, 12, 6.5F, 9, 15, 8.5F}, {4, 9.5F, 9, 6, 11.5F, 12}},
        {{0, 4, 7, 5, 6, 9}},
    }),
    /** Where a trunk goes into the ground. */
    ROOT(Place.BESIDE, true, new float[][][] {
        {{0, 0, 5, 3, 6, 10}, {3, 0, 5.5F, 7, 3, 9.5F}},
        {{0, 0, 7, 4, 4, 12}, {4, 0, 8, 9, 2, 11}},
        {{0, 0, 3, 3, 5, 8}, {3, 0, 4, 6, 2, 7}},
    }),
    /** Bracket fungi, one above the other. */
    FUNGUS(Place.BESIDE, true, new float[][][] {
        {{0, 4, 4, 4, 5.5F, 11}, {0, 9, 7, 3, 10, 13}},
        {{0, 6, 5, 3, 7, 10}, {0, 10, 3, 4, 11.5F, 9}, {0, 2, 8, 2, 3, 12}},
        {{0, 7, 6, 4, 8.5F, 12}},
    }),
    /** A ring of bark around the place where a branch has been. */
    KNOT(Place.BESIDE, true, new float[][][] {
        {{0, 9.5F, 5, 1.5F, 11, 11}, {0, 5, 5, 1.5F, 6.5F, 11}, {0, 6.5F, 5, 1.5F, 9.5F, 6.5F}, {0, 6.5F, 9.5F, 1.5F, 9.5F, 11}},
        {{0, 7, 6, 1.25F, 8, 11}, {0, 3, 6, 1.25F, 4, 11}, {0, 4, 6, 1.25F, 7, 7}, {0, 4, 10, 1.25F, 7, 11}},
        {{0, 12, 4, 1.5F, 13, 8}, {0, 8, 4, 1.5F, 9, 8}, {0, 9, 4, 1.5F, 12, 5}, {0, 9, 7, 1.5F, 12, 8}, {0, 10, 5, 0.5F, 11, 7}},
    }),
    /** A fallen twig. */
    TWIG(Place.ON_TOP, true, new float[][][] {
        {{3, 0, 7, 13, 1, 8}, {8, 0, 8, 9, 1, 12}, {5, 0, 4, 6, 1, 7}},
        {{2, 0, 5, 6, 1, 6}, {6, 0, 6, 10, 1, 7}, {10, 0, 7, 14, 1, 8}, {7, 0, 7, 8, 1, 11}},
        {{5, 0, 4, 6, 1, 13}, {6, 0, 9, 9, 1, 10}},
    }),
    PEBBLES(Place.ON_TOP, true, new float[][][] {
        {{3, 0, 4, 5, 1, 6}, {9, 0, 10, 12, 2, 13}, {11, 0, 4, 12, 1, 5}},
        {{6, 0, 6, 9, 1.5F, 8}, {10, 0, 8, 11, 1, 9}},
        {{2, 0, 10, 4, 1, 12}, {4, 0, 12, 5, 1, 13}, {10, 0, 3, 13, 1.5F, 5}, {12, 0, 11, 13, 1, 13}},
    }),
    /** Threads of moss or of roots, under an overhang. */
    THREADS(Place.BELOW, true, new float[][][] {
        {{3, 9, 4, 4, 16, 5}, {8, 5, 7, 9, 16, 8}, {11, 11, 10, 12, 16, 11}, {5, 12, 11, 6, 16, 12}},
        {{4, 7, 8, 5, 16, 9}, {6, 12, 5, 7, 16, 6}, {10, 10, 11, 11, 16, 12}, {12, 6, 6, 13, 16, 7}, {9, 13, 3, 10, 16, 4}},
        {{7, 4, 9, 8, 16, 10}, {10, 9, 6, 11, 16, 7}, {4, 11, 4, 5, 16, 5}},
    }),
    /** A row along the edge that is at the turned side. Much thinner and shorter than the game's icicle block. */
    ICICLES(Place.BELOW, true, new float[][][] {
        {{13, 13.5F, 2, 15, 16, 4}, {13.5F, 10.5F, 2.5F, 14.5F, 13.5F, 3.5F}, {14, 13, 6, 15, 16, 7}, {13.5F, 11, 9, 14.5F, 16, 10}, {14, 14, 12, 15, 16, 13}},
        {{14, 12, 1, 15, 16, 2}, {14, 14, 4, 15, 16, 5}, {13, 13, 7, 15, 16, 9}, {13.5F, 10, 7.5F, 14.5F, 13, 8.5F}, {14, 12.5F, 12, 15, 16, 13}},
        {{13.5F, 13, 4, 14.5F, 16, 5}, {14, 11.5F, 7, 15, 16, 8}, {13.5F, 14, 10, 14.5F, 16, 11}, {13.5F, 11, 13, 14.5F, 16, 14}},
    }),
    /** In the corner of a ceiling, with a picture that has holes: see {@link GrowthQuads}. */
    COBWEB(Place.BELOW, false, new float[][][] {{}, {}, {}}),
    BARNACLES(Place.BESIDE, false, new float[][][] {
        {{0, 3, 3, 1, 5, 5}, {0, 6, 8, 1.5F, 8, 10}, {0, 9, 4, 1, 11, 6}, {0, 4, 6, 0.75F, 5, 7}, {0, 11, 10, 1, 13, 12}},
        {{0, 5, 6, 1.5F, 7, 8}, {0, 7, 8, 1, 9, 10}, {0, 3, 9, 1, 5, 11}, {0, 8, 5, 0.75F, 9, 6}},
        {{0, 2, 4, 1, 4, 6}, {0, 4, 6, 1.5F, 6, 8}, {0, 7, 5, 1, 9, 7}, {0, 6, 9, 1, 8, 11}, {0, 10, 8, 1.5F, 12, 10}, {0, 9, 11, 0.75F, 10, 12}},
    }),
    SEA_STAR(Place.BESIDE, false, new float[][][] {
        {{0, 6.5F, 6.5F, 1.25F, 9.5F, 9.5F}, {0, 9.5F, 7.5F, 1, 13, 8.5F}, {0, 7.75F, 3, 1, 8.75F, 6.5F}, {0, 7.75F, 9.5F, 1, 8.75F, 13},
            {0, 3.5F, 5.5F, 1, 6.5F, 6.75F}, {0, 3.5F, 9.25F, 1, 6.5F, 10.5F}},
        {{0, 7, 7, 1.25F, 9, 9}, {0, 9, 7.5F, 1, 11.5F, 8.5F}, {0, 7.75F, 4.5F, 1, 8.75F, 7}, {0, 7.75F, 9, 1, 8.75F, 11.5F},
            {0, 4.5F, 6, 1, 7, 7}, {0, 4.5F, 9, 1, 7, 10}},
        {{0, 5.5F, 7, 1.25F, 8.5F, 10}, {0, 8.5F, 8, 1, 12, 9}, {0, 6.75F, 3.5F, 1, 7.75F, 7}, {0, 6.75F, 10, 1, 7.75F, 13.5F},
            {0, 2.5F, 6, 1, 5.5F, 7.25F}, {0, 2.5F, 9.75F, 1, 5.5F, 11}},
    });

    /** Where it is, seen from the block it grows out of, and so what its boxes are measured in. */
    enum Place {
        /** On any side. The boxes are for the block to the east. */
        BESIDE,
        /** In the block above, turned any way. */
        ON_TOP,
        /** In the block below, turned any way. */
        BELOW
    }

    public static final int VARIANTS = 3;
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private final Place place;
    private final boolean hasShadow;
    /** For each variant some boxes in pixels. */
    private final float[][][] boxes;

    Growth(Place place, boolean hasShadow, float[][][] boxes) {
        this.place = place;
        this.hasShadow = hasShadow;
        this.boxes = boxes;
    }

    Place place() {
        return place;
    }

    /** Whether grid rays know of it. What is left out is under water, or as thin as a cobweb. */
    public boolean hasShadow() {
        return hasShadow;
    }

    /**
     * Whether visual snow lies on it, where it would lie on a block in the same place. What lies on the ground has none: where
     * there is snow it would be the ground's, and nothing is drawn in that.
     */
    boolean takesSnow() {
        return this == CACTUS_ARM || this == BRANCH || this == FUNGUS;
    }

    /** Whether it is of wood, and so has bark on all of its sides. */
    boolean isWood() {
        return this == BRANCH || this == ROOT || this == KNOT || this == TWIG;
    }

    /**
     * The boxes in the block at {@code side}, in blocks: the three lowest places and the three highest. {@code turn} is level, and
     * where the east of the boxes goes if they are above or below.
     */
    public float[][] boxes(Direction side, Direction turn, int variant) {
        float[][] placed = new float[boxes[variant].length][];
        for (int number = 0; number < placed.length; number++) {
            float[] box = boxes[variant][number].clone();
            boolean isUpright = place == Place.ON_TOP || place == Place.BELOW;
            if (side.getAxis() == Direction.Axis.Y && !isUpright) {
                box = side == Direction.UP
                    ? new float[] {box[1], box[0], box[2], box[4], box[3], box[5]}
                    : new float[] {box[1], 16 - box[3], box[2], box[4], 16 - box[0], box[5]};
            }
            placed[number] = turned(box, side.getAxis() == Direction.Axis.Y ? turn : side);
        }
        return placed;
    }

    private static float[] turned(float[] box, Direction east) {
        float[] turned = switch (east) {
            case WEST -> new float[] {16 - box[3], box[1], 16 - box[5], 16 - box[0], box[4], 16 - box[2]};
            case SOUTH -> new float[] {16 - box[5], box[1], box[0], 16 - box[2], box[4], box[3]};
            case NORTH -> new float[] {box[2], box[1], 16 - box[3], box[5], box[4], 16 - box[0]};
            default -> box.clone();
        };
        for (int index = 0; index < turned.length; index++) {
            turned[index] /= 16.0F;
        }
        return turned;
    }

    static List<Direction> sides() {
        return SIDES;
    }

    /** How many of the places where it could be have it, from 0 to 1. */
    public float share(RenderSettings.Extras extras) {
        RenderSettings.Scattered row = switch (this) {
            case CACTUS_ARM -> extras.cactusArms();
            case BRANCH -> extras.branches();
            case ROOT -> extras.roots();
            case FUNGUS -> extras.fungi();
            case KNOT -> extras.knots();
            case TWIG -> extras.twigs();
            case PEBBLES -> extras.pebbles();
            case THREADS -> extras.threads();
            case ICICLES -> extras.icicles();
            case COBWEB -> extras.cobwebs();
            case BARNACLES, SEA_STAR -> extras.seaLife();
        };
        return row.isOn() ? row.share() : 0.0F;
    }
}
