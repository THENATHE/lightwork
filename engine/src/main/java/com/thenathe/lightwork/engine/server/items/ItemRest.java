package com.thenathe.lightwork.engine.server.items;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.core.Optimization;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Whether an item lies so still that its next tick can only come out the same. The game goes on doing that tick, with its
 * age, its pickup delay, its merging and even the tiny movement it always has. Only the looks around are left out: for
 * water, for blocks and entities it could be stuck in, for the ground it falls on and for blocks that react to it.
 *
 * <p>Nobody has to say when that is over. Before each tick the item compares everything these looks depend on with how it
 * was, which are a few blocks and a few of its own values. So it also notices changes made by other mods.
 */
public final class ItemRest {
    /** The game only lets a lying item fall every fourth tick, so this has one of those in it. */
    private static final int TICKS_TO_SETTLE = 5;
    /** How long to leave an item alone that lies on something that reacts. */
    private static final int TICKS_TO_RETRY = 40;
    /** Every so often it looks around as always, should there be anything that isn't compared here. */
    private static final int TICKS_BETWEEN_LOOKS = 40;
    /** The square of the movement that is too small for the game to move the item. */
    private static final double STILL = 1.0E-7;

    private final Optimization row;
    private final Counter rested;
    private final Counter full;
    private final Counter woken;

    /** Those of the level the item is in. */
    private @Nullable ServerLevel level;
    private @Nullable SolidEntities solidEntities;
    private int settled;
    private @Nullable Vec3 position;
    private @Nullable Vec3 movement;
    private BlockPos firstBlock = BlockPos.ZERO;
    private BlockPos lastBlock = BlockPos.ZERO;
    private BlockState[] blocks = {};
    private boolean isResting;

    /** Lit TNT that lies still is the same case as an item, so there is a row for each. */
    public ItemRest(Optimization row) {
        this.row = row;
        rested = Counter.of(row.id() + ".rested");
        full = Counter.of(row.id() + ".full");
        woken = Counter.of(row.id() + ".woken");
    }

    public static void register() {
        SolidEntities.register();
    }

    /** At the start of a tick, for all of it. */
    public boolean start(Entity item, ServerLevel level) {
        boolean wasResting = isResting;
        isResting = settled >= TICKS_TO_SETTLE && row.isActive() && isUntouched(item, level) && (item.tickCount + item.getId()) % TICKS_BETWEEN_LOOKS != 0;
        if (isResting) {
            rested.add();
        } else {
            full.add();
            if (wasResting && settled == 0) {
                woken.add();
            }
        }
        return isResting;
    }

    public boolean isResting() {
        return isResting;
    }

    /** What the game's {@code move} leaves of the movement of an item that lies on a block. */
    public static Vec3 movementAfterFalling(Vec3 movement, float blockSpeedFactor) {
        return new Vec3(movement.x * blockSpeedFactor, 0, movement.z * blockSpeedFactor);
    }

    /** After a real {@code move}. */
    public void compareMove(Vec3 expected, Vec3 actual) {
        if (!expected.equals(actual)) {
            settled = 0;
        }
    }

    /** At the end of a tick. */
    public void end(Entity item, ServerLevel level) {
        boolean isStill = item.position() == position && lies(item);
        position = item.position();
        movement = item.getDeltaMovement();
        if (isResting) {
            return;
        }
        if (settled < 0) {
            settled++;
        } else if (!isStill) {
            settled = 0;
        } else if (settled == 0) {
            settled = remember(item, level) ? 1 : -TICKS_TO_RETRY;
        } else if (areBlocksSame(level)) {
            settled = Math.min(settled + 1, TICKS_TO_SETTLE);
        } else {
            settled = 0;
        }
    }

    private boolean isUntouched(Entity item, ServerLevel level) {
        // both are new objects whenever anybody sets them, also to the same values
        boolean isSame = item.position() == position && item.getDeltaMovement() == movement && lies(item) && areBlocksSame(level)
                && !solidEntitiesOf(level).mayBeNear(item.blockPosition()) && level.getWorldBorder().isWithinBounds(item.getBoundingBox().inflate(1));
        if (!isSame) {
            settled = 0;
        }
        return isSame;
    }

    private SolidEntities solidEntitiesOf(ServerLevel level) {
        if (this.level != level) {
            this.level = level;
            solidEntities = SolidEntities.in(level);
        }
        return solidEntities;
    }

    private static boolean lies(Entity item) {
        return item.onGround() && !item.noPhysics && item.mainSupportingBlockPos.isPresent() && item.getDeltaMovement().horizontalDistanceSqr() < STILL
                && item.fallDistance == 0 && item.getRemainingFireTicks() <= 0 && !item.isNoGravity() && !item.isPassenger() && !item.isVehicle()
                && !item.isOnPortalCooldown() && !item.isInWater() && !item.isInLava();
    }

    /** False if one of the blocks around the item does something with it. */
    private boolean remember(Entity item, ServerLevel level) {
        AABB box = item.getBoundingBox();
        firstBlock = new BlockPos(Mth.floor(box.minX - 1.0E-5), Mth.floor(box.minY - 1), Mth.floor(box.minZ - 1.0E-5));
        lastBlock = new BlockPos(Mth.floor(box.maxX + 1.0E-5), Mth.floor(box.maxY + 1.0E-5), Mth.floor(box.maxZ + 1.0E-5));
        blocks = new BlockState[(lastBlock.getX() - firstBlock.getX() + 1) * (lastBlock.getY() - firstBlock.getY() + 1) * (lastBlock.getZ() - firstBlock.getZ() + 1)];
        int next = 0;
        for (BlockPos pos : BlockPos.betweenClosed(firstBlock, lastBlock)) {
            BlockState state = level.getBlockState(pos);
            if (TouchyBlocks.reacts(state)) {
                return false;
            }
            blocks[next++] = state;
        }
        return true;
    }

    private boolean areBlocksSame(ServerLevel level) {
        int next = 0;
        for (BlockPos pos : BlockPos.betweenClosed(firstBlock, lastBlock)) {
            if (level.getBlockState(pos) != blocks[next++]) {
                return false;
            }
        }
        return true;
    }
}
