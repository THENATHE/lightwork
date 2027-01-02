package com.thenathe.lightwork.mixin.speedups;

import com.thenathe.lightwork.speedups.RendererSlot;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Gives each block entity type a place to remember its renderer (speedups.RendererSlot). */
@Mixin(BlockEntityType.class)
abstract class BlockEntityTypeMixin implements RendererSlot {
    // Not volatile: the record's fields are final, so a thread that sees the record sees its
    // contents, and one that sees an older record (or none) just asks the map.
    @Unique
    private RendererSlot.@Nullable Remembered lightwork$remembered;

    @Override
    public RendererSlot.@Nullable Remembered lightwork$remembered() {
        return lightwork$remembered;
    }

    @Override
    public void lightwork$remember(RendererSlot.Remembered remembered) {
        lightwork$remembered = remembered;
    }
}
