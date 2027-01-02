package com.thenathe.lightwork.engine.terrain;

import com.thenathe.lightwork.engine.mixin.client.chunks.SectionManagerAccessor;
import com.thenathe.lightwork.engine.mixin.client.chunks.WorldRendererAccessor;
import it.unimi.dsi.fastutil.longs.LongCollection;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

/** The chunks that Sodium counts as complete, and those its renderer knows of. Only loaded with Sodium. */
final class SodiumChunks implements MissingChunks.NearRenderer {
    private final ClientLevel level;
    private final RenderSectionManager manager;
    private final SectionStorage sections;

    private SodiumChunks(ClientLevel level, RenderSectionManager manager) {
        this.level = level;
        this.manager = manager;
        this.sections = ((SectionManagerAccessor) manager).lightwork$sections();
    }

    static @Nullable SodiumChunks of(ClientLevel level) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        RenderSectionManager manager = renderer == null ? null : ((WorldRendererAccessor) renderer).lightwork$sectionManager();
        return manager == null ? null : new SodiumChunks(level, manager);
    }

    @Override
    public LongCollection complete() {
        return ChunkTrackerHolder.get(level).getReadyChunks();
    }

    /** All sections of a chunk are added together, so one of them tells of it. */
    @Override
    public boolean knows(long chunk) {
        return sections.getCurrent(ChunkPos.getX(chunk), level.getMinSectionY(), ChunkPos.getZ(chunk)) != null;
    }

    @Override
    public void add(long chunk) {
        manager.onChunkAdded(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
    }
}
