package com.thenathe.lightwork.engine.network.link;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Function;
import net.minecraft.SharedConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A chunk in our own form. The type's name has the game's protocol in it, as the form is made of the game's own numbers for
 * blocks: two versions that talk to each other through a translator keep to the game's packet.
 *
 * <p>Up to 2.2.3 the types had Headroom's name, and a game or server of that age is talked to with those.
 *
 * @param registries puts the registries of the connection to a buffer, for reading the chunk
 */
public record ChunkPayload(Type<ChunkPayload> type, byte[] form, Function<ByteBuf, RegistryFriendlyByteBuf> registries) implements CustomPacketPayload {
    /** Our packet is only used up to this size, which is well under what the game and Fabric allow. */
    public static final int MOST_BYTES = 1_000_000;

    /** A chunk by itself. */
    public static final Type<ChunkPayload> WHOLE = type("lightwork", "chunk");
    public static final Type<ChunkPayload> FORMER_WHOLE = type("headroom", "chunk");
    /** A chunk that may name pieces of earlier ones. */
    public static final Type<ChunkPayload> IN_PIECES = type("lightwork", "chunk_pieces");
    public static final Type<ChunkPayload> FORMER_IN_PIECES = type("headroom", "chunk_pieces");

    static final List<Type<ChunkPayload>> TYPES = List.of(WHOLE, IN_PIECES, FORMER_WHOLE, FORMER_IN_PIECES);

    private static Type<ChunkPayload> type(String namespace, String name) {
        return new Type<>(Identifier.fromNamespaceAndPath(namespace, name + "/" + SharedConstants.getProtocolVersion()));
    }

    public boolean isWhole() {
        return type == WHOLE || type == FORMER_WHOLE;
    }

    /** What to ask for the chunk with, when it can't be put together: the server knows the types of one age. */
    Type<MissingPiecePayload> missingType() {
        return type == FORMER_WHOLE || type == FORMER_IN_PIECES ? MissingPiecePayload.FORMER_TYPE : MissingPiecePayload.TYPE;
    }

    public static StreamCodec<RegistryFriendlyByteBuf, ChunkPayload> codec(Type<ChunkPayload> type) {
        return StreamCodec.of((output, payload) -> output.writeByteArray(payload.form()),
                input -> new ChunkPayload(type, input.readByteArray(MOST_BYTES),
                        bytes -> new RegistryFriendlyByteBuf(bytes, input.registries(), input.ids())));
    }

    /** Without the bytes, as this ends up in logs. */
    @Override
    public String toString() {
        return "ChunkPayload[" + type.id() + ", " + form.length + " bytes]";
    }
}
