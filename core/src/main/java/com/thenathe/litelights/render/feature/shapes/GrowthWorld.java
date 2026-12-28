package com.thenathe.litelights.render.feature.shapes;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

/**
 * The world as {@link GrowthRules} looks at it while a chunk section is being built on some worker.
 *
 * <p>A mesh is built from a copy that ends two blocks outside of its section with some renderers, and the crown of a tree can be
 * thirty blocks above its foot. So everything further away than that is read from the level itself. The level can change
 * meanwhile, and a read that meets such a change counts as air: the change has the section built again.
 */
public final class GrowthWorld implements GrowthRules.World {
    /** Around a section, as far as every renderer's copy goes. */
    private static final int COPIED = 2;
    private static final int LAST = 15;

    private final ClientLevel level;
    private final @Nullable BlockAndTintGetter copy;
    private final int originX;
    private final int originY;
    private final int originZ;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private @Nullable LevelChunk lastChunk;

    /** For a block of a mesh that is built from {@code copy}. */
    GrowthWorld(ClientLevel level, BlockAndTintGetter copy, BlockPos host) {
        this.level = level;
        this.copy = copy;
        this.originX = host.getX() & ~LAST;
        this.originY = host.getY() & ~LAST;
        this.originZ = host.getZ() & ~LAST;
    }

    /** The level alone. */
    public GrowthWorld(ClientLevel level) {
        this.level = level;
        this.copy = null;
        this.originX = 0;
        this.originY = 0;
        this.originZ = 0;
    }

    @Override
    public BlockState at(int x, int y, int z) {
        if (copy != null && isCopied(x - originX) && isCopied(y - originY) && isCopied(z - originZ)) {
            return copy.getBlockState(pos.set(x, y, z));
        }
        if (level.isOutsideBuildHeight(y)) {
            return Blocks.AIR.defaultBlockState();
        }
        try {
            LevelChunk chunk = chunkAt(x, z);
            return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos.set(x, y, z));
        } catch (RuntimeException changing) {
            return Blocks.AIR.defaultBlockState();
        }
    }

    private static boolean isCopied(int inSection) {
        return inSection >= -COPIED && inSection <= LAST + COPIED;
    }

    private @Nullable LevelChunk chunkAt(int x, int z) {
        int chunkX = SectionPos.blockToSectionCoord(x);
        int chunkZ = SectionPos.blockToSectionCoord(z);
        if (lastChunk == null || lastChunk.getPos().x() != chunkX || lastChunk.getPos().z() != chunkZ) {
            lastChunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        }
        return lastChunk;
    }

    @Override
    public boolean isFreezing(int x, int y, int z) {
        Holder<Biome> biome = biomeAt(x, y, z);
        return biome != null && biome.value().coldEnoughToSnow(pos.set(x, y, z), level.getSeaLevel());
    }

    @Override
    public boolean isSea(int x, int y, int z) {
        Holder<Biome> biome = biomeAt(x, y, z);
        return biome != null && (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH));
    }

    private @Nullable Holder<Biome> biomeAt(int x, int y, int z) {
        try {
            return level.getBiome(pos.set(x, y, z));
        } catch (RuntimeException changing) {
            return null;
        }
    }

    @Override
    public int seaLevel() {
        return level.getSeaLevel();
    }

    @Override
    public boolean isDark(int x, int y, int z) {
        pos.set(x, y, z);
        return copy != null && copy.getBrightness(LightLayer.BLOCK, pos) == 0 && copy.getBrightness(LightLayer.SKY, pos) == 0;
    }
}
