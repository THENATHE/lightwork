package com.thenathe.lightwork.farterrain.seedhelper;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The seed helper's two messages, on one channel each (docs/FAR-TERRAIN.md, "The seed helper"):
 * a client with Lightwork asks, the server's Lightwork answers. Plain data, shared by both
 * sides; nothing here names a client class, so it loads on a dedicated server.
 *
 * <ul>
 *   <li>{@link Request}: the client's protocol version and the dimension it asks for.</li>
 *   <li>{@link Reply}: the server's protocol version, whether it shares the seed with this player
 *   (and why not, if not), the seed when it does, and the server's world-generation fingerprint
 *   (what the client compares with its own to say which mods and packs differ).</li>
 * </ul>
 * A newer side's message is read by an older one as far as the fields go; a protocol older than
 * {@link #PROTOCOL} on either side gets a reply saying so and no seed. The structure rules that go with
 * the seed travel apart, in {@link RulesPayload}.
 *
 * <p>Up to 2.2.3 the channels had LiteLights' name. Both sides still know those, so that either can be older: a
 * message has the type of its channel, a request goes out on the one the server has, and its reply comes back on the
 * same.
 */
public final class SeedPayloads {
    public static final int PROTOCOL = 1;
    static final String FORMER_NAMESPACE = "litelights";
    /** Far beyond any real fingerprint (a large modpack's is tens of kilobytes). */
    private static final int MAX_REPLY_BYTES = 4 << 20;
    private static boolean registered;
    private static final StreamCodec<ByteBuf, Map<String, String>> ENTRIES =
        ByteBufCodecs.<ByteBuf, String, String, Map<String, String>>map(size -> new TreeMap<>(), ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8);

    private SeedPayloads() {
    }

    public record Request(Type<Request> type, int protocol, String dimension) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lightwork", "seed_request"));
        public static final Type<Request> FORMER_TYPE = new Type<>(Identifier.fromNamespaceAndPath(FORMER_NAMESPACE, "seed_request"));

        static StreamCodec<ByteBuf, Request> codec(Type<Request> type) {
            return StreamCodec.composite(ByteBufCodecs.VAR_INT, Request::protocol, ByteBufCodecs.STRING_UTF8, Request::dimension,
                (protocol, dimension) -> new Request(type, protocol, dimension));
        }

        /** The type of the reply that whoever asked this way listens for. */
        Type<Reply> replyType() {
            return type == FORMER_TYPE ? Reply.FORMER_TYPE : Reply.TYPE;
        }
    }

    /**
     * @param refusal empty when the seed is sent; otherwise "off", "not_allowed", "offline_mode",
     *                "too_often" or "protocol"
     */
    public record Reply(Type<Reply> type, int protocol, String refusal, long seed, Map<String, String> fingerprint) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lightwork", "seed_reply"));
        public static final Type<Reply> FORMER_TYPE = new Type<>(Identifier.fromNamespaceAndPath(FORMER_NAMESPACE, "seed_reply"));

        static StreamCodec<ByteBuf, Reply> codec(Type<Reply> type) {
            return StreamCodec.composite(ByteBufCodecs.VAR_INT, Reply::protocol, ByteBufCodecs.STRING_UTF8, Reply::refusal,
                ByteBufCodecs.LONG, Reply::seed, ENTRIES, Reply::fingerprint,
                (protocol, refusal, seed, fingerprint) -> new Reply(type, protocol, refusal, seed, fingerprint));
        }

        public boolean shared() {
            return refusal.isEmpty();
        }

        /** Never the seed. */
        @Override
        public String toString() {
            return "Reply[protocol " + protocol + ", " + (shared() ? "seed shared" : "refused: " + refusal) + ", " + fingerprint.size() + " entries]";
        }
    }

    /** Registers every message's type; both sides call it as they start, and it runs once. */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        for (CustomPacketPayload.Type<Request> type : List.of(Request.TYPE, Request.FORMER_TYPE)) {
            PayloadTypeRegistry.serverboundPlay().register(type, Request.codec(type));
        }
        for (CustomPacketPayload.Type<Reply> type : List.of(Reply.TYPE, Reply.FORMER_TYPE)) {
            PayloadTypeRegistry.clientboundPlay().registerLarge(type, Reply.codec(type), MAX_REPLY_BYTES);
        }
        for (CustomPacketPayload.Type<RulesPayload> type : List.of(RulesPayload.TYPE, RulesPayload.FORMER_TYPE)) {
            PayloadTypeRegistry.clientboundPlay().registerLarge(type, RulesPayload.codec(type), RulesPayload.MAX_BYTES);
        }
    }
}
