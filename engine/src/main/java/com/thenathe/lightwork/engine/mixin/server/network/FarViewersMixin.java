package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.FarViewers;
import java.util.Set;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class FarViewersMixin implements FarViewers {
    @Shadow
    @Final
    private Entity entity;
    @Shadow
    @Final
    private Set<ServerPlayerConnection> seenBy;

    @Override
    public boolean lightwork$areAllFar() {
        for (ServerPlayerConnection viewer : seenBy) {
            if (viewer.getPlayer().distanceToSqr(entity) < FAR * FAR) {
                return false;
            }
        }
        return true;
    }
}
