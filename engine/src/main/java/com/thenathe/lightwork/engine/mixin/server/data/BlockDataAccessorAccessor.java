package com.thenathe.lightwork.engine.mixin.server.data;

import net.minecraft.server.commands.data.BlockDataAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlockDataAccessor.class)
public interface BlockDataAccessorAccessor {
    @Accessor("entity")
    BlockEntity lightwork$entity();
}
