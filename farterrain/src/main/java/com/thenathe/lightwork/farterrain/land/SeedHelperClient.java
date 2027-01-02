package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.api.LightworkApi;
import com.thenathe.lightwork.farterrain.seedhelper.RulesPayload;
import com.thenathe.lightwork.farterrain.seedhelper.SeedPayloads;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.Nullable;

/**
 * The client's side of Lightwork's seed helper on a server ({@code SeedHelperServer}): asks once
 * a connection, and only when seed generation wants a seed and the server offers the channel (a
 * server without Lightwork never hears from it). The reply is kept in memory for the connection
 * only: the seed is never written to disk from here or to the log.
 */
final class SeedHelperClient {
    /** How long to wait for the helper before going on with a seed the player gave. */
    static final long WAIT_NANOS = 5_000_000_000L;

    /**
     * What the server's helper sent: the seed (null when it refused), the server's world
     * generation fingerprint entries (null when none came), and why it refused ("" when it didn't).
     */
    record Reply(@Nullable Long seed, @Nullable Map<String, String> fingerprint, String refusal) {
        @Override
        public String toString() {
            return "Reply[" + (seed == null ? "no seed" : "a seed") + ", " + (fingerprint == null ? "no fingerprint" : fingerprint.size() + " entries")
                + ", " + refusal + "]";
        }
    }

    private static @Nullable Object askedConnection;

    private SeedHelperClient() {
    }

    /** Listens for the helper's reply and for the structure rules it sends (zipped, GenerationRules), as the module starts. */
    static void register(Consumer<Reply> replied, Consumer<byte[]> rulesSent) {
        SeedPayloads.register();
        for (CustomPacketPayload.Type<SeedPayloads.Reply> type : List.of(SeedPayloads.Reply.TYPE, SeedPayloads.Reply.FORMER_TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(type, (reply, context) -> {
                Map<String, String> fingerprint = reply.fingerprint().isEmpty() ? null : Map.copyOf(reply.fingerprint());
                if (reply.shared()) {
                    // 26.4's servers no longer send the seed's hash; the helper's seed tells this client what it is.
                    LightworkApi.world().learnSeed(reply.seed());
                }
                replied.accept(new Reply(reply.shared() ? reply.seed() : null, fingerprint, reply.refusal()));
            });
        }
        for (CustomPacketPayload.Type<RulesPayload> type : List.of(RulesPayload.TYPE, RulesPayload.FORMER_TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(type, (rules, context) -> rulesSent.accept(rules.packed()));
        }
    }

    /** The channel this server's Lightwork can be asked on, or null without one. */
    private static CustomPacketPayload.@Nullable Type<SeedPayloads.Request> channel() {
        return Stream.of(SeedPayloads.Request.TYPE, SeedPayloads.Request.FORMER_TYPE).filter(ClientPlayNetworking::canSend).findFirst().orElse(null);
    }

    /** Whether this server's Lightwork can be asked: it registered the channel. */
    static boolean available() {
        return Minecraft.getInstance().getConnection() != null && channel() != null;
    }

    /** Asks once a connection; returns whether a request went out now. */
    static boolean ask(String dimension) {
        Object connection = Minecraft.getInstance().getConnection();
        if (connection == null || connection == askedConnection || !available()) {
            return false;
        }
        askedConnection = connection;
        ClientPlayNetworking.send(new SeedPayloads.Request(channel(), SeedPayloads.PROTOCOL, dimension));
        return true;
    }

    /** Whether this connection was already asked. */
    static boolean asked() {
        Object connection = Minecraft.getInstance().getConnection();
        return connection != null && connection == askedConnection;
    }
}
