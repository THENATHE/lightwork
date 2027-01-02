package com.thenathe.lightwork.lighting.resources;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Light blocks whose shadows the player switches on and off with a row of their own, {@code lights.casts.<id>}. A row is for
 * every kind and state of its blocks that gives any light, however little, and nothing else has a say in them.
 */
public enum ShadowGroup {
    ENDER_CHEST_AND_BREWING_STAND("ender_chest_and_brewing_stand", true, EnderChestBlock.class, BrewingStandBlock.class),
    RESPAWN_ANCHOR("respawn_anchor", true, RespawnAnchorBlock.class),
    VAULTS_AND_TRIAL_SPAWNERS("vaults_and_trial_spawners", true, VaultBlock.class, TrialSpawnerBlock.class),
    AMETHYST("amethyst", false, AmethystClusterBlock.class),
    END_ROD("end_rod", false, EndRodBlock.class),
    LAVA("lava", true, LiquidBlock.class),
    LAVA_CAULDRON("lava_cauldron", false, LavaCauldronBlock.class),
    SEA_PICKLES("sea_pickles", false, SeaPickleBlock.class);

    public static final Predicate<ShadowGroup> DEFAULTS = group -> group.isOnByDefault;

    public final String id;
    public final boolean isOnByDefault;
    private final List<Class<? extends Block>> blocks;

    @SafeVarargs
    ShadowGroup(String id, boolean isOnByDefault, Class<? extends Block>... blocks) {
        this.id = id;
        this.isOnByDefault = isOnByDefault;
        this.blocks = List.of(blocks);
    }

    /** Null for a block that has no row. */
    public static @Nullable ShadowGroup of(BlockState state) {
        for (ShadowGroup group : values()) {
            if (group.blocks.stream().anyMatch(type -> type.isInstance(state.getBlock()))) {
                return group;
            }
        }

        return null;
    }

    public static Map<ShadowGroup, Boolean> defaults() {
        return Stream.of(values()).collect(Collectors.toMap(group -> group, group -> group.isOnByDefault));
    }
}
