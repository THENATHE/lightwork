package net.typho.vibrancy.mixin.storage;

import com.thenathe.vibrancyvulkanized.air.SectionContents;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.typho.vibrancy.ext.ChunkBuildOutputExt;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkBuildOutput.class)
public class ChunkBuildOutputMixin implements ChunkBuildOutputExt {
    @Unique
    private @Nullable SectionContents vibrancy$contents;

    @Override
    public SectionContents vibrancy$getContents() {
        return vibrancy$contents == null ? SectionContents.without((ChunkBuildOutput) (Object) this) : vibrancy$contents;
    }

    @Override
    public void vibrancy$setContents(SectionContents contents) {
        vibrancy$contents = contents;
    }
}
