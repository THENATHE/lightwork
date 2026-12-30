package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.compat.SharedSpaces;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The kinds of block spaces that Joinery shares between several small blocks. What stands in such a space is only known once
 * a world has it, so these are added to {@link BlockKinds} while the game runs, and the grid sends what is new.
 *
 * <p>A space's shapes are the faces that its model draws. That way each piece casts its shadow from where it is seen, and
 * so do the rails between posts, half-size redstone and whatever else only Joinery's own model knows of. Used by the
 * workers that build sections, one at a time.
 */
final class SharedKinds {
    /** With more words of shapes than this everything is worked out again, which leaves only the spaces there still are: 16 MiB. */
    private static final int MANY_SHAPE_WORDS = 1 << 22;
    /** For tests: every space casts the shadow of its outline, as one that is drawn from too many faces does. */
    private static final boolean TAKES_OUTLINES = Boolean.getBoolean("litelights.debug.outlinesOfSpaces");
    private static final Direction[] SIDEWAYS = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    /** What stands in a space, how the wind moves it (one of {@link GridFormat#KIND_SWAYS_AS_GRASS} and those after it, or 0), and what its four bits say. */
    record Space(BlockShapes shapes, int sway, int sort) {
    }

    private final SharedSpaces spaces = SharedSpaces.get();
    private final BlockStateModelSet models;
    private final BlockKinds kinds;
    private final KindTables tables;
    private final FaceReader reader;
    private final BlockKinds.Builder ordinary;
    private final RandomSource random = RandomSource.create(0L);
    private KindTables.Added sent;
    private boolean saidWhyNotDrawn;
    private volatile boolean hasNew;
    private volatile boolean isFull;

    SharedKinds(BlockStateModelSet models, BlockKinds kinds) {
        this.models = models;
        this.kinds = kinds;
        tables = KindTables.after(kinds.kindWords(), kinds.shapeWords(), kinds.maskWords(), GridFormat.MOST_SHAPES_PER_SPACE);
        reader = new FaceReader(tables, true);
        ordinary = new BlockKinds.Builder(models, tables);
        sent = tables.beginning();
    }

    /** What stands in a space that Joinery draws, or null for a block that is drawn as any other is. */
    @Nullable Space at(ClientLevel level, BlockPos pos, BlockState host) {
        if (!spaces.isShared(level, pos, host)) {
            return isBesideShared(level, pos, host) ? new Space(drawnAt(level, pos, host), 0, GridFormat.BLOCK_SPECIAL) : null;
        }
        List<BlockState> pieces = new ArrayList<>();
        spaces.forEachPiece(level, pos, host, (state, x, y, z) -> pieces.add(state));
        boolean isAllPlants = pieces.stream().allMatch(piece -> kinds.sortOf(piece) == GridFormat.BLOCK_PLANT);
        int[] sways = pieces.stream().mapToInt(kinds::swayOf).distinct().toArray();
        // one that sways beside one that doesn't, or in another way: the kind has one answer for all of it
        int sway = sways.length == 1 ? sways[0] : 0;
        return new Space(drawnAt(level, pos, host), sway, isAllPlants ? GridFormat.BLOCK_PLANT : GridFormat.BLOCK_SPECIAL);
    }

    /** Whether an ordinary fence, pane or wall stands beside a shared space, where Joinery draws its rails as they fit the posts there. */
    private boolean isBesideShared(ClientLevel level, BlockPos pos, BlockState state) {
        if (!spaces.active() || !(state.getBlock() instanceof CrossCollisionBlock || state.getBlock() instanceof WallBlock)) {
            return false;
        }
        try {
            for (Direction side : SIDEWAYS) {
                BlockPos beside = pos.relative(side);
                if (spaces.isShared(level, beside, level.getBlockState(beside))) {
                    return true;
                }
            }
        } catch (RuntimeException changing) {
            // the block there changes right now, which has this section built again
            return false;
        }
        return false;
    }

    private synchronized BlockShapes drawnAt(ClientLevel level, BlockPos pos, BlockState host) {
        try {
            List<KindTables.Face> faces = new ArrayList<>();
            SpriteFinder sprites = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).spriteFinder();
            QuadEmitter emitter = Renderer.get().quadEmitter(quad -> reader.add(quad, sprites.find(quad), faces));
            random.setSeed(host.getSeed(pos));
            SharedSpaces.readShapes(() -> models.get(host).emitQuads(emitter, level, pos, host, random, side -> false));
            if (!TAKES_OUTLINES && !tables.isTooMuch(faces, List.of())) {
                // Joinery takes back what the renderer moves the host's model by, which isn't done here
                Vec3 shift = host.getOffset(pos);
                return new BlockShapes(faces, List.of()).movedBy((float) shift.x, (float) shift.y, (float) shift.z);
            }
        } catch (RuntimeException | LinkageError unreadable) {
            if (!saidWhyNotDrawn) {
                saidWhyNotDrawn = true;
                LiteLightsClient.LOG.warn("Grid rays: couldn't read how a shared block space is drawn; such spaces cast the shadow of their outline", unreadable);
            }
        }
        return outlineOf(spaces.outlineAt(level, pos, host));
    }

    private static BlockShapes outlineOf(@Nullable VoxelShape outline) {
        if (outline == null || outline.isEmpty()) {
            return BlockShapes.NONE;
        }
        List<AABB> boxes = outline.toAabbs();
        if (boxes.size() > GridFormat.MOST_SHAPES_PER_SPACE) {
            boxes = List.of(outline.bounds());
        }
        return new BlockShapes(List.of(), boxes.stream().map(BlockKinds::boxOf).toList());
    }

    /** The shapes of an ordinary block, for one that something of a shared space beside it reaches into. */
    private synchronized BlockShapes ordinary(BlockState state, BlockPos pos) {
        if (state.isAir() || kinds.codeOf(state) == GridFormat.CODE_NOTHING) {
            return BlockShapes.NONE;
        }
        Vec3 shift = state.getOffset(pos);
        return ordinary.shapesOf(state).movedBy((float) shift.x, (float) shift.y, (float) shift.z);
    }

    /** The same for a section, by the places of its blocks. */
    SpacesOfSection.Kinds around(int originX, int originY, int originZ) {
        return new SpacesOfSection.Kinds() {
            @Override
            public int codeOf(BlockShapes shapes, int sway) {
                return SharedKinds.this.codeOf(shapes, sway);
            }

            @Override
            public int codeOfOrdinary(BlockState state) {
                return state.isAir() ? GridFormat.CODE_NOTHING : kinds.codeOf(state);
            }

            @Override
            public BlockShapes ordinary(BlockState state, int block) {
                return SharedKinds.this.ordinary(state, new BlockPos(originX + (block & 15), originY + (block >> 8), originZ + (block >> 4 & 15)));
            }
        };
    }

    /** A code of {@link GridFormat} for these shapes, which is that of the same ones before. Nothing if there are too many of them. */
    private synchronized int codeOf(BlockShapes shapes, int sway) {
        if (shapes.isEmpty()) {
            return GridFormat.CODE_NOTHING;
        }
        int before = tables.kindCount();
        int kind = tables.kind(shapes.faces(), shapes.boxes(), sway);
        hasNew |= tables.kindCount() > before;
        isFull |= tables.shapeWordCount() > MANY_SHAPE_WORDS || kind < 0 && !tables.isTooMuch(shapes.faces(), shapes.boxes());
        return kind < 0 ? GridFormat.CODE_NOTHING : GridFormat.FIRST_KIND_CODE + kind;
    }

    /** Whether so many different spaces were seen, most of them long changed again, that it is time to begin anew. */
    boolean isFull() {
        return isFull;
    }

    /** What the graphics card doesn't have yet, or null. A section that names a new kind was handed over after the kind was made. */
    KindTables.@Nullable Added takeNew() {
        if (!hasNew) {
            return null;
        }
        synchronized (this) {
            hasNew = false;
            tables.check();
            sent = tables.addedSince(sent);
            return sent;
        }
    }

    /** Everything these kinds have, for a buffer that has to be filled again. */
    synchronized KindTables.Added all() {
        return tables.addedSince(tables.beginning());
    }
}
