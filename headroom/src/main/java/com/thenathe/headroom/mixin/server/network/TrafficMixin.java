package com.thenathe.headroom.mixin.server.network;

import com.thenathe.headroom.network.Traffic;
import io.netty.channel.ChannelPipeline;
import net.minecraft.network.BandwidthDebugMonitor;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class TrafficMixin {
    @Inject(method = "configureSerialization", at = @At("HEAD"))
    private static void headroom$countWhatGoesThrough(ChannelPipeline pipeline, PacketFlow inbound, boolean isLocal, @Nullable BandwidthDebugMonitor monitor,
                                                       CallbackInfo callback) {
        Traffic.watch(pipeline, inbound, isLocal);
    }
}
