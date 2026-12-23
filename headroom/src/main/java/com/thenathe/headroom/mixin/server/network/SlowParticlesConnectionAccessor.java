package com.thenathe.headroom.mixin.server.network;

import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerCommonPacketListenerImpl.class)
public interface SlowParticlesConnectionAccessor {
    @Accessor("connection")
    Connection headroom$slowParticlesConnection();
}
