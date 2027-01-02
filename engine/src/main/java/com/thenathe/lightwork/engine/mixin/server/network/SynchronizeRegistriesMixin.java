package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.network.JoinPackets;
import com.thenathe.lightwork.engine.network.NetworkRows;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import net.minecraft.server.packs.repository.KnownPack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SynchronizeRegistriesTask.class)
abstract class SynchronizeRegistriesMixin {
    @Shadow
    @Final
    private LayeredRegistryAccess<RegistryLayer> registries;

    @WrapMethod(method = "sendRegistries")
    private void lightwork$sendRemembered(Consumer<Packet<?>> connection, Set<KnownPack> negotiatedPacks, Operation<Void> original) {
        if (NetworkRows.REGISTRY_CACHE.isActive()) {
            JoinPackets.REGISTRIES.get(registries, negotiatedPacks, packets -> original.call(packets, negotiatedPacks)).forEach(connection);
        } else {
            original.call(connection, negotiatedPacks);
        }
    }
}
