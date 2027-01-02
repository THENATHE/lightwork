package com.thenathe.lightwork.lighting.mixin.storage;

import com.thenathe.lightwork.lighting.air.SectionContents;
import com.thenathe.lightwork.lighting.ext.ChunkBuildOutputExt;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkBuildOutput.class)
public class ChunkBuildOutputMixin implements ChunkBuildOutputExt {
    @Unique
    private @Nullable SectionContents lightwork$contents;

    @Override
    public SectionContents lightwork$getContents() {
        return lightwork$contents == null ? SectionContents.without((ChunkBuildOutput) (Object) this) : lightwork$contents;
    }

    @Override
    public void lightwork$setContents(SectionContents contents) {
        lightwork$contents = contents;
    }
}
