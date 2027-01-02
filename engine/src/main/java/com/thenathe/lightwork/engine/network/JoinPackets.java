package com.thenathe.lightwork.engine.network;

import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.repository.KnownPack;

/** The packets with the registries and tags of the server that runs here. */
public final class JoinPackets {
    public static final RememberedRegistries<LayeredRegistryAccess<RegistryLayer>, KnownPack, Packet<?>> REGISTRIES = new RememberedRegistries<>();

    private JoinPackets() {
    }
}
