package com.thenathe.lightwork.engine.mixin.client.network;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerLightSectionStorage.class)
public interface LightStorageAccessor {
    /** Without an entry for sections that hold no light. */
    @Accessor("sectionStates")
    Long2ByteMap lightwork$sectionStates();

    /** Light that arrived and wasn't taken over yet. */
    @Accessor("queuedSections")
    Long2ObjectMap<DataLayer> lightwork$queuedSections();

    @Invoker("getDataLayer")
    @Nullable DataLayer lightwork$getDataLayer(long section, boolean isUpdating);
}
