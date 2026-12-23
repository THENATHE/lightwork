package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Tells the light shaders which sprite lies under another one on the sides of grass blocks, see {@code covered_sprite.glsl}.
 * Both come from the model in use, so it still holds when a resource pack changes the textures, and nothing is left out if
 * its model has only one face there.
 */
public final class CoveredSprite {
    private static final int UNIFORM_BYTES = 32;

    private static final BindGroupLayout BIND_GROUP_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_CoveredSprite", UniformType.UNIFORM_BUFFER)
            .build();

    private static @Nullable GpuBuffer grass;
    /** For textures other than the block atlas. */
    private static @Nullable GpuBuffer nothing;

    // what the buffer was made from
    private static @Nullable GpuTextureView blockTexture;
    private static @Nullable BlockStateModelSet models;

    private CoveredSprite() {
    }

    static BindGroupLayout getBindGroupLayout() {
        return BIND_GROUP_LAYOUT;
    }

    /** Outside of render passes. */
    public static void prepare() {
        var minecraft = Minecraft.getInstance();
        var currentTexture = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTexture().textureView();
        var currentModels = minecraft.getModelManager().getBlockStateModelSet();

        if (grass != null && blockTexture == currentTexture && models == currentModels) {
            return;
        }

        close();
        var side = new ArrayList<BlockStateModelPart>();
        currentModels.get(Blocks.GRASS_BLOCK.defaultBlockState()).collectParts(RandomSource.create(0), side);
        var sprites = side.stream()
                .flatMap(part -> part.getQuads(Direction.NORTH).stream())
                .map(quad -> quad.materialInfo().sprite())
                .toList();
        boolean isCovered = sprites.size() == 2 && sprites.get(0) != sprites.get(1);

        grass = isCovered ? createBuffer(sprites.get(0), sprites.get(1)) : createBuffer(null, null);
        nothing = createBuffer(null, null);
        blockTexture = currentTexture;
        models = currentModels;
    }

    private static GpuBuffer createBuffer(@Nullable TextureAtlasSprite covered, @Nullable TextureAtlasSprite cover) {
        ByteBuffer data = MemoryUtil.memAlloc(UNIFORM_BYTES);

        try {
            putArea(data, covered);
            putArea(data, cover);
            return RenderSystem.getDevice().createBuffer(() -> "Covered sprite", GpuBuffer.USAGE_UNIFORM, data.flip());
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** Without a sprite it is an area that no texture coordinate is in. */
    private static void putArea(ByteBuffer data, @Nullable TextureAtlasSprite sprite) {
        if (sprite == null) {
            data.putFloat(2.0F).putFloat(2.0F).putFloat(3.0F).putFloat(3.0F);
        } else {
            data.putFloat(sprite.getU0()).putFloat(sprite.getV0()).putFloat(sprite.getU1()).putFloat(sprite.getV1());
        }
    }

    /** For passes that draw with the given texture. */
    static void bind(RenderPass pass, GpuTextureView texture) {
        GpuBuffer buffer = texture == blockTexture ? grass : nothing;

        if (buffer != null) {
            pass.setUniform("u_CoveredSprite", buffer);
        }
    }

    public static void close() {
        if (grass != null) {
            grass.close();
        }

        if (nothing != null) {
            nothing.close();
        }

        grass = null;
        nothing = null;
        blockTexture = null;
        models = null;
    }
}
