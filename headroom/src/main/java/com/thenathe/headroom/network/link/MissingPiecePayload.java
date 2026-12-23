package com.thenathe.headroom.network.link;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The game asks for a chunk again that it couldn't put together, and for the game's own packets from then on. */
public record MissingPiecePayload(int x, int z) implements CustomPacketPayload {
    public static final Type<MissingPiecePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("headroom", "missing_piece"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MissingPiecePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, MissingPiecePayload::x, ByteBufCodecs.INT, MissingPiecePayload::z, MissingPiecePayload::new);

    @Override
    public Type<MissingPiecePayload> type() {
        return TYPE;
    }
}
