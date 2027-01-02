package com.thenathe.lightwork.engine.mixin.server.world;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
interface ChunkMapAccessor {
    @Invoker("getPlayerViewDistance")
    int lightwork$viewDistance(ServerPlayer player);
}
