package com.thenathe.lightwork.farterrain.seedhelper;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The seed helper's third message, from the server alone: where its structures go and in which
 * biomes (GenerationRules), for a client that is sent the seed. It has a channel of its own, so the
 * seed's two stay as every older side knows them, and the packet is nothing but the zipped JSON,
 * whose format is written inside it: no version of either side can fail to read the packet itself.
 */
public record RulesPayload(Type<RulesPayload> type, byte[] packed) implements CustomPacketPayload {
    static final int MAX_BYTES = 4 << 20;
    public static final Type<RulesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lightwork", "generation_rules"));
    /** For a client up to 2.2.3 ({@link SeedPayloads}). */
    public static final Type<RulesPayload> FORMER_TYPE = new Type<>(Identifier.fromNamespaceAndPath(SeedPayloads.FORMER_NAMESPACE, "generation_rules"));

    public static StreamCodec<ByteBuf, RulesPayload> codec(Type<RulesPayload> type) {
        return StreamCodec.of((buffer, rules) -> buffer.writeBytes(rules.packed()), buffer -> {
            byte[] packed = new byte[buffer.readableBytes()];
            buffer.readBytes(packed);
            return new RulesPayload(type, packed);
        });
    }

    @Override
    public String toString() {
        return "RulesPayload[" + packed.length + " bytes]";
    }
}
