package com.thenathe.vibrancyvulkanized.resources;

import com.thenathe.litelights.api.Ores;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Why the light of a block casts shadows, or why it doesn't. Every light block does unless it is dim, a plant one can see
 * through, a part of redstone, an ore or lava that flows. It goes by what a block is and how bright it is and not by its name, so it
 * holds for the blocks of other mods; single blocks that are to be different are in {@link LightShadowList}, and those the
 * player decides about in {@link ShadowGroup}.
 *
 * <p>Only shadows go by this. The light itself is the same either way.
 */
public enum LightShadowRule {
    SWITCHED_ON(true, "own row, starts on"),
    SWITCHED_OFF(false, "own row, starts off"),
    LISTED(true, "exception"),
    LISTED_AS_NONE(false, "exception"),
    FLOWING(false, "flowing lava"),
    REDSTONE(false, "redstone part"),
    ORE(false, "ore"),
    SEE_THROUGH(false, "see-through or plant"),
    DIM(false, "level 7 or below"),
    BRIGHT(true, "level above 7");

    /** The light of a redstone torch. What is no brighter casts no shadows. */
    public static final int BRIGHTEST_DIM = 7;

    public final boolean casts;
    /** For the list in docs/LIGHT-SHADOWS.md. */
    public final String description;

    LightShadowRule(boolean casts, String description) {
        this.casts = casts;
        this.description = description;
    }

    /** {@code isOn} is what the player's rows say. Tags have to be loaded to tell an ore. */
    public static LightShadowRule of(BlockState state, LightShadowList exceptions, Predicate<ShadowGroup> isOn) {
        if (state.getBlock() instanceof LiquidBlock && !state.getFluidState().isSource()) {
            return FLOWING;
        }

        ShadowGroup group = ShadowGroup.of(state);

        if (group != null) {
            return isOn.test(group) ? SWITCHED_ON : SWITCHED_OFF;
        }

        Boolean listed = exceptions.casts(state);

        if (listed != null) {
            return listed ? LISTED : LISTED_AS_NONE;
        }

        if (state.isSignalSource()) {
            return REDSTONE;
        }

        if (Ores.isOre(state)) {
            return ORE;
        }

        if (isSeeThrough(state)) {
            return SEE_THROUGH;
        }

        return state.getLightEmission() <= BRIGHTEST_DIM ? DIM : BRIGHT;
    }

    /** Plants, whatever goes into a composter among them, and what isn't drawn at all. Never a full block, such as a shroomlight. */
    private static boolean isSeeThrough(BlockState state) {
        if (state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
            return false;
        }

        if (state.getRenderShape() == RenderShape.INVISIBLE && !state.hasBlockEntity()) {
            return true;
        }

        var block = state.getBlock();
        return block instanceof VegetationBlock || block instanceof GrowingPlantBlock || block instanceof MultifaceBlock
                || block instanceof BonemealableBlock || isCompostable(block.asItem());
    }

    private static boolean isCompostable(Item item) {
        return item.builtInRegistryHolder().areComponentsBound() && item.components().has(DataComponents.COMPOSTABLE);
    }
}
