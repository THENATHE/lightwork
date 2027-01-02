package com.thenathe.lightwork.lighting.dynamic;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * What the light of something that moves looks like when it is drawn as a lamp. LambDynamicLights only says how bright it is.
 * The colour is that of the block it is or is like, from the same files as for blocks in the world.
 */
final class GlowInfo {
    /** What a torch has. */
    private static final float BRIGHTNESS = 0.5F;
    private static final int TORCH_LUMINANCE = 14;
    private static final float LEAST_RADIUS = 4.0F;
    private static final Vector3f WARM = new Vector3f(1.0F, 1.0F, 0.59F);

    private GlowInfo() {
    }

    /** {@code stack} is what glows if that is something the entity holds or wears, or else empty. */
    static BlockLightType.Raytraced.Info of(Entity entity, ItemStack stack, int luminance) {
        Block block = stack.isEmpty() ? blockOf(entity) : blockOf(stack);

        if (block == null) {
            // the light of a glowing effect has the colour of its outline
            boolean hasOutline = stack.isEmpty() && entity.isCurrentlyGlowing();
            return plain(hasOutline ? ARGB.vector3fFromRGB24(entity.getTeamColor()) : WARM, luminance);
        }

        BlockLightType.Raytraced.Info lamp = find(BlockLightType.Raytraced.registry, block);

        if (lamp != null) {
            return lamp;
        }

        BlockLightType.Subtle.Info small = find(BlockLightType.Subtle.registry, block);
        return plain(small == null ? WARM : ARGB.vector3fFromRGB24(small.color()), luminance);
    }

    private static @Nullable Block blockOf(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item) {
            return item.getBlock();
        }

        if (stack.is(Items.LAVA_BUCKET)) {
            return Blocks.LAVA;
        }

        if (stack.is(Items.BLAZE_ROD) || stack.is(Items.BLAZE_POWDER) || stack.is(Items.FIRE_CHARGE)) {
            return Blocks.FIRE;
        }

        return stack.is(Items.GLOW_INK_SAC) || stack.is(Items.GLOW_ITEM_FRAME) || stack.is(Items.GLOW_BERRIES) ? Blocks.GLOW_LICHEN : null;
    }

    private static @Nullable Block blockOf(Entity entity) {
        if (entity.isOnFire()) {
            return Blocks.FIRE;
        }

        if (entity instanceof ItemEntity item) {
            return blockOf(item.getItem());
        }

        if (entity instanceof FallingBlockEntity falling) {
            return falling.getBlockState().getBlock();
        }

        EntityType<?> type = entity.getType();

        if (type == EntityTypes.MAGMA_CUBE) {
            return Blocks.MAGMA_BLOCK;
        }

        if (type == EntityTypes.BLAZE || type == EntityTypes.FIREBALL || type == EntityTypes.SMALL_FIREBALL) {
            return Blocks.FIRE;
        }

        return type == EntityTypes.GLOW_SQUID || entity instanceof GlowItemFrame ? Blocks.GLOW_LICHEN : null;
    }

    /** Blocks that aren't lit when they are placed have it in one of their other states. */
    private static <T> @Nullable T find(Map<BlockState, T> registry, Block block) {
        T usual = registry.get(block.defaultBlockState());

        if (usual != null) {
            return usual;
        }

        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            T info = registry.get(state);

            if (info != null) {
                return info;
            }
        }

        return null;
    }

    /** A light in this colour that is to a torch what its level is to that of one. */
    static BlockLightType.Raytraced.Info plain(Vector3f color, int luminance) {
        float strongest = Math.max(color.x, Math.max(color.y, color.z));
        Vector3f hue = strongest > 0.0F ? color.div(strongest, new Vector3f()) : new Vector3f(1.0F);
        float share = Math.min(luminance / (float) TORCH_LUMINANCE, 1.0F);
        float radius = Math.max(RaytracedLight.MAX_LIGHT_RADIUS * share, LEAST_RADIUS);
        return new BlockLightType.Raytraced.Info(hue.mul(BRIGHTNESS * share), radius, new Vector3f(), 0.0F);
    }
}
