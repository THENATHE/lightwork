package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.render.RenderSettingsAccess;
import com.thenathe.litelights.render.compat.SharedSpaces;
import com.thenathe.litelights.render.feature.shapes.Growth;
import com.thenathe.litelights.render.feature.shapes.GrowthRules;
import com.thenathe.litelights.render.feature.shapes.ThickPart;
import com.thenathe.litelights.render.feature.vegetation.VegetationMaterials;
import com.thenathe.litelights.render.material.MaterialClassifier;
import com.thenathe.litelights.render.material.MaterialIds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * What every block state is to a grid ray: nothing, a solid cube, or a kind with shapes of its own
 * ({@link KindTables}). Worked out once for all states, on a worker, from the models and textures in use; a
 * resource reload makes it again.
 *
 * <p>A block's shapes are the faces of its model, so stairs, fences in every connection, panes, chains and
 * lanterns cast what is drawn, and leaves, bars and trapdoors let light through their holes. Translucent faces
 * (stained glass, ice, water) cast nothing. A block that is drawn by a block entity instead of a model (a chest, a
 * banner, a sign) casts the boxes of its outline.
 */
public final class BlockKinds {
    private static final int QUARTERS = 4;

    /** By {@link Block#getId}: a {@code CODE} of {@link GridFormat}. */
    private final int[] codes;
    /** By the same: what a special block's four bits say in its section's record. */
    private final byte[] sorts;
    private final int[] kindWords;
    private final int[] shapeWords;
    private final int[] maskWords;
    /** What {@link #growthIndex} says, or empty while nothing grows out of blocks. */
    private final int[] growthCodes;
    /** The kinds of shared block spaces, null without Joinery. */
    private @Nullable SharedKinds shared;

    private BlockKinds(int[] codes, byte[] sorts, int[] growthCodes, KindTables tables) {
        this.codes = codes;
        this.sorts = sorts;
        this.growthCodes = growthCodes;
        this.kindWords = tables.kindWords();
        this.shapeWords = tables.shapeWords();
        this.maskWords = tables.maskWords();
    }

    public int codeOf(BlockState state) {
        int id = Block.getId(state);
        return id >= 0 && id < codes.length ? codes[id] : GridFormat.CODE_NOTHING;
    }

    /** Of the air that something grows into (3D Details). */
    public int codeOf(GrowthRules.Placed placed) {
        int index = growthIndex(placed.growth(), placed.side(), placed.turn(), placed.variant());
        return index < growthCodes.length ? growthCodes[index] : GridFormat.CODE_NOTHING;
    }

    private static int growthIndex(Growth growth, Direction side, Direction turn, int variant) {
        int turned = (growth.ordinal() * Direction.values().length + side.ordinal()) * QUARTERS + turn.get2DDataValue();
        return turned * Growth.VARIANTS + variant;
    }

    /**
     * What a block with a kind is to a ray that doesn't look at shapes: {@link GridFormat#BLOCK_LEAVES},
     * {@link GridFormat#BLOCK_PLANT}, or {@link GridFormat#BLOCK_SPECIAL} for everything it has to look at.
     */
    public int sortOf(BlockState state) {
        int id = Block.getId(state);
        return id >= 0 && id < sorts.length ? sorts[id] : GridFormat.BLOCK_SPECIAL;
    }

    /** How the wind moves a block, one of {@link GridFormat#KIND_SWAYS_AS_GRASS} and those after it, or 0. */
    int swayOf(BlockState state) {
        int code = codeOf(state);
        int flags = code < GridFormat.FIRST_KIND_CODE ? 0 : kindWords[(code - GridFormat.FIRST_KIND_CODE) * GridFormat.KIND_WORDS + 1];
        return flags & (GridFormat.KIND_SWAYS_AS_GRASS | GridFormat.KIND_SWAYS_AS_PLANT | GridFormat.KIND_IS_UPPER_HALF);
    }

    @Nullable SharedKinds shared() {
        return shared;
    }

    int[] kindWords() {
        return kindWords;
    }

    int[] shapeWords() {
        return shapeWords;
    }

    int[] maskWords() {
        return maskWords;
    }

    public int kindCount() {
        return kindWords.length / GridFormat.KIND_WORDS;
    }

    /** Reads models and textures, which the game has ready from the end of a resource load on. Any thread. */
    public static BlockKinds build() {
        BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        Builder builder = new Builder(models, new KindTables());
        int size = Block.BLOCK_STATE_REGISTRY.size();
        int[] codes = new int[size];
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            int id = Block.getId(state);
            if (id < 0 || id >= size) {
                continue;
            }
            try {
                codes[id] = builder.codeOf(state);
            } catch (RuntimeException error) {
                // another mod's model that can't be read this way: it has the shadow of a full block or none
                codes[id] = state.isSolidRender() ? GridFormat.CODE_SOLID : GridFormat.CODE_NOTHING;
            }
        }
        if (builder.kindsLeftOut > 0) {
            LiteLightsClient.LOG.warn("Grid rays: {} block states have more shapes than there is room for and cast no shadow", builder.kindsLeftOut);
        }
        int[] kindWords = builder.tables.kindWords();
        byte[] sorts = new byte[size];
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            int id = Block.getId(state);
            if (id >= 0 && id < size) {
                sorts[id] = (byte) sortOf(state, codes[id], kindWords);
            }
        }
        int[] growthCodes = RenderSettingsAccess.current().shapes().extras().isAnyOn() ? builder.growthCodes() : new int[0];
        builder.tables.check();
        BlockKinds kinds = new BlockKinds(codes, sorts, growthCodes, builder.tables);
        if (SharedSpaces.get().active()) {
            kinds.shared = new SharedKinds(models, kinds);
        }
        return kinds;
    }

    private static int sortOf(BlockState state, int code, int[] kindWords) {
        if (code < GridFormat.FIRST_KIND_CODE) {
            return GridFormat.BLOCK_SPECIAL;
        }
        int kind = code - GridFormat.FIRST_KIND_CODE;
        if (KindTables.isCubeWithHoles(kindWords, kind)) {
            return GridFormat.BLOCK_LEAVES;
        }
        // grass, flowers, crops and vines, but not bars or a door with a window
        if (KindTables.isLooseWithHoles(kindWords, kind) && hasNoCollision(state)) {
            return GridFormat.BLOCK_PLANT;
        }
        return GridFormat.BLOCK_SPECIAL;
    }

    /**
     * Whether a block is nothing to a ray though it has a model: growth that lies flat on the block behind it, whose
     * only shadow would be a blotch on that block right under itself. Glow lichen's own light is a small glow that
     * sends no shadow rays (Vibrancy's block light files), so with this it neither casts a shadow nor makes one. The
     * list is {@link GridRays#castsNothing}, which the scene of hardware rays goes by as well.
     */
    static boolean castsNothing(BlockState state) {
        return GridRays.castsNothing(state);
    }

    static KindTables.Box boxOf(AABB box) {
        return new KindTables.Box((float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ);
    }

    private static boolean hasNoCollision(BlockState state) {
        try {
            return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        } catch (RuntimeException error) {
            return false;
        }
    }

    static final class Builder {
        private static final Direction[] DIRECTIONS = Direction.values();

        private final BlockStateModelSet models;
        private final KindTables tables;
        private final FaceReader reader;
        private final RandomSource random = RandomSource.create(0L);
        private final List<BlockStateModelPart> parts = new ArrayList<>();
        private int kindsLeftOut;

        Builder(BlockStateModelSet models, KindTables tables) {
            this.models = models;
            this.tables = tables;
            reader = new FaceReader(tables, false);
        }

        int codeOf(BlockState state) {
            if (state.isAir() || castsNothing(state)) {
                return GridFormat.CODE_NOTHING;
            }
            if (state.getRenderShape() == RenderShape.MODEL && state.isSolidRender()) {
                return GridFormat.CODE_SOLID;
            }
            BlockShapes shapes = shapesOf(state);
            if (shapes.faces().isEmpty()) {
                return kindOf(List.of(), shapes.boxes(), 0);
            }
            return isWholeCube(shapes.faces()) ? GridFormat.CODE_SOLID : kindOf(shapes.faces(), List.of(), swayOf(state));
        }

        /** The faces of a block's model, or the boxes of its outline if they are too many or a block entity draws it. */
        BlockShapes shapesOf(BlockState state) {
            if (state.getRenderShape() == RenderShape.MODEL) {
                List<KindTables.Face> faces = facesOf(state);
                if (faces.size() > GridFormat.MOST_SHAPES_PER_KIND) {
                    return new BlockShapes(List.of(), outlineOf(state));
                }
                if (!faces.isEmpty()) {
                    return new BlockShapes(faces, List.of());
                }
            }
            // portals have an outline too, but they are light and not matter
            return state.hasBlockEntity() && !state.is(BlockTags.PORTALS) ? new BlockShapes(List.of(), outlineOf(state)) : BlockShapes.NONE;
        }

        /** How the wind moves a block whose model is in {@link #parts}, as its vertices are told by its textures' material. */
        private int swayOf(BlockState state) {
            return switch (VegetationMaterials.checkModel(MaterialClassifier.forBlock(state), parts)) {
                case MaterialIds.GRASS -> GridFormat.KIND_SWAYS_AS_GRASS;
                case MaterialIds.GRASS_UPPER -> GridFormat.KIND_SWAYS_AS_GRASS | GridFormat.KIND_IS_UPPER_HALF;
                case MaterialIds.PLANT -> GridFormat.KIND_SWAYS_AS_PLANT;
                case MaterialIds.PLANT_UPPER -> GridFormat.KIND_SWAYS_AS_PLANT | GridFormat.KIND_IS_UPPER_HALF;
                default -> 0;
            };
        }

        int[] growthCodes() {
            int[] codes = new int[Growth.values().length * DIRECTIONS.length * QUARTERS * Growth.VARIANTS];
            for (Growth growth : Growth.values()) {
                if (!growth.hasShadow()) {
                    continue;
                }
                for (Direction side : DIRECTIONS) {
                    for (Direction turn : Direction.Plane.HORIZONTAL) {
                        // what is beside its block is only ever turned that way
                        if (side.getAxis() != Direction.Axis.Y && turn != side) {
                            continue;
                        }
                        for (int variant = 0; variant < Growth.VARIANTS; variant++) {
                            codes[growthIndex(growth, side, turn, variant)] = kindOf(List.of(), boxesOf(growth.boxes(side, turn, variant)), 0);
                        }
                    }
                }
            }
            return codes;
        }

        private static List<KindTables.Box> boxesOf(float[][] growth) {
            List<KindTables.Box> boxes = new ArrayList<>();
            for (float[] box : growth) {
                // an arm begins inside of its cactus, which is a block of its own
                boxes.add(new KindTables.Box(Math.max(box[0], 0.0F), Math.max(box[1], 0.0F), Math.max(box[2], 0.0F),
                    Math.min(box[3], 1.0F), Math.min(box[4], 1.0F), Math.min(box[5], 1.0F)));
            }
            return boxes;
        }

        private int kindOf(List<KindTables.Face> faces, List<KindTables.Box> boxes, int sway) {
            if (faces.isEmpty() && boxes.isEmpty()) {
                return GridFormat.CODE_NOTHING;
            }
            int kind = tables.kind(faces, boxes, sway);
            if (kind < 0) {
                kindsLeftOut++;
                return GridFormat.CODE_NOTHING;
            }
            return GridFormat.FIRST_KIND_CODE + kind;
        }

        private List<KindTables.Face> facesOf(BlockState state) {
            random.setSeed(42L);
            parts.clear();
            models.get(state).collectParts(random, parts);
            List<KindTables.Face> faces = new ArrayList<>();
            for (BlockStateModelPart part : parts) {
                if (part instanceof ThickPart thick) {
                    reader.add(thick.shadowFaces(), faces);
                    continue;
                }
                for (Direction direction : DIRECTIONS) {
                    reader.add(part.getQuads(direction), faces);
                }
                reader.add(part.getQuads(null), faces);
            }
            return faces;
        }

        /** Whether each of the six sides of the block is closed by a face without holes, as for a furnace or a full cube of another mod. */
        private static boolean isWholeCube(List<KindTables.Face> faces) {
            int closed = 0;
            for (KindTables.Face face : faces) {
                if (face.mask() != 0) {
                    continue;
                }
                int side = KindTables.sideClosedBy(face);
                if (side >= 0) {
                    closed |= 1 << side;
                }
            }
            return closed == 0b111111;
        }

        private static List<KindTables.Box> outlineOf(BlockState state) {
            List<AABB> outline = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
            List<KindTables.Box> boxes = new ArrayList<>();
            if (outline.size() > GridFormat.MOST_SHAPES_PER_KIND) {
                AABB bounds = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
                outline = List.of(bounds);
            }
            for (AABB box : outline) {
                boxes.add(boxOf(box));
            }
            return boxes;
        }
    }
}
