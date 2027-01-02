package com.thenathe.lightwork.lighting.resources;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What {@link LightShadowRule} comes to for the block states there are. A lamp ({@code lightwork:raytraced}) has its shadows
 * already, unless the rule says it has none. Everything else with a light, such as glowstone, keeps that as it is and only
 * gets the shadows of a lamp.
 */
public final class ShadowCasters {
    // both replaced as a whole
    private static volatile Map<BlockState, Caster> casters = Map.of();
    private static volatile Set<BlockState> lampsWithout = Set.of();

    private ShadowCasters() {
    }

    /**
     * A light that is no lamp and casts shadows. {@code isFullBlock} is whether it fills its block and so is only seen from the
     * sides that are free. {@code isLiquid} is for lava, which has its shadows from its surface ({@code LavaSpots}).
     */
    public record Caster(int level, boolean isFullBlock, boolean isLiquid) {
        public Caster(int level, boolean isFullBlock) {
            this(level, isFullBlock, false);
        }

    }

    /** {@code lamps} are the states that are lamps. Returns whether anything is different from before. */
    public static boolean load(LightShadowList exceptions, Predicate<ShadowGroup> isOn, Set<BlockState> lamps) {
        Map<BlockState, Caster> newCasters = new IdentityHashMap<>();
        Set<BlockState> newWithout = new HashSet<>();

        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (lamps.contains(state)) {
                if (!LightShadowRule.of(state, exceptions, isOn).casts) {
                    newWithout.add(state);
                }
            } else if (state.getLightEmission() > 0 && LightShadowRule.of(state, exceptions, isOn).casts) {
                newCasters.put(state, casterOf(state));
            }
        }

        boolean isSame = newWithout.equals(lampsWithout) && newCasters.keySet().equals(Set.copyOf(casters.keySet()));
        casters = newCasters;
        lampsWithout = newWithout;
        return !isSame;
    }

    private static Caster casterOf(BlockState state) {
        boolean isFullBlock = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return new Caster(state.getLightEmission(), isFullBlock, state.getBlock() instanceof LiquidBlock);
    }

    /** By block state: every light that casts shadows and is no lamp. */
    public static Map<BlockState, Caster> casters() {
        return casters;
    }

    /** Whether a lamp only gives light. */
    public static boolean isWithoutShadows(BlockState lamp) {
        return lampsWithout.contains(lamp);
    }
}
