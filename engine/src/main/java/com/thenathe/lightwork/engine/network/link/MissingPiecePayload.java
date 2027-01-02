package com.thenathe.lightwork.engine.network.link;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The game asks for a chunk again that it couldn't put together, and for the game's own packets from then on. */
public record MissingPiecePayload(Type<MissingPiecePayload> type, int x, int z) implements CustomPacketPayload {
    public static final Type<MissingPiecePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lightwork", "missing_piece"));
    /** For a server up to 2.2.3 ({@link ChunkPayload}). */
    public static final Type<MissingPiecePayload> FORMER_TYPE = new Type<>(Identifier.fromNamespaceAndPath("headroom", "missing_piece"));

    static StreamCodec<RegistryFriendlyByteBuf, MissingPiecePayload> codec(Type<MissingPiecePayload> type) {
        return StreamCodec.composite(ByteBufCodecs.INT, MissingPiecePayload::x, ByteBufCodecs.INT, MissingPiecePayload::z,
                (x, z) -> new MissingPiecePayload(type, x, z));
    }
}
