package com.thenathe.lightwork.engine.network.link;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.SharedBytes;
import com.thenathe.lightwork.engine.network.share.Sharing;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.zip.Deflater;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.PacketListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends chunks in our own form to players whose game has said that it reads it, and turns them back into the game's packet
 * on the other side before anything there sees them. Everyone else gets the game's packet, and so does a chunk that would
 * be too large.
 */
public final class ChunkLink {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter SENT = Counter.of("network.chunk_link.sent");
    private static final Counter SHARED = Counter.of("network.chunk_link.shared");
    private static final Counter READ = Counter.of("network.chunk_link.read");
    private static final Counter MISSING = Counter.of("network.chunk_cache.missing");
    private static final Counter GAME_BYTES = Counter.of("network.chunk_link.game_bytes_compressed");
    private static final Counter OUR_BYTES = Counter.of("network.chunk_link.our_bytes_compressed");

    /** Only used on the server's thread. */
    private static final Map<ServerGamePacketListenerImpl, SentPieces> SENT_PIECES = new WeakHashMap<>();
    /** By the listener, which is a new one for every server the game joins, as it is there. */
    private static final Map<PacketListener, PieceReader> READERS = new WeakHashMap<>();

    private ChunkLink() {
    }

    /** From the entrypoint, on both sides. A game without the mod never says that it reads these, and is never sent any. */
    public static void register() {
        for (CustomPacketPayload.Type<ChunkPayload> type : ChunkPayload.TYPES) {
            PayloadTypeRegistry.clientboundPlay().registerLarge(type, ChunkPayload.codec(type), ChunkPayload.MOST_BYTES + 256);
        }
        for (CustomPacketPayload.Type<MissingPiecePayload> type : List.of(MissingPiecePayload.TYPE, MissingPiecePayload.FORMER_TYPE)) {
            PayloadTypeRegistry.serverboundPlay().register(type, MissingPiecePayload.codec(type));
            ServerPlayNetworking.registerGlobalReceiver(type, (missing, context) -> sendAgain(context.player(), missing));
        }
    }

    private static boolean reads(ServerGamePacketListenerImpl listener, CustomPacketPayload.Type<ChunkPayload> type,
            CustomPacketPayload.Type<ChunkPayload> former) {
        return ServerPlayNetworking.canSend(listener, type) || ServerPlayNetworking.canSend(listener, former);
    }

    public static boolean readsPieces(ServerGamePacketListenerImpl listener) {
        if (!NetworkRows.CHUNK_CACHE.isActive() || !reads(listener, ChunkPayload.IN_PIECES, ChunkPayload.FORMER_IN_PIECES)) {
            return false;
        }
        SentPieces sent = SENT_PIECES.get(listener);
        return sent == null || !sent.isLost();
    }

    public static boolean readsWhole(ServerGamePacketListenerImpl listener) {
        return NetworkRows.CHUNK_LINK.isActive() && reads(listener, ChunkPayload.WHOLE, ChunkPayload.FORMER_WHOLE);
    }

    public static Packet<?> inPieces(ServerGamePacketListenerImpl listener, ClientboundLevelChunkWithLightPacket packet) {
        List<byte[]> pieces = split(packet, listener.player.registryAccess(), NetworkRows.CHUNK_CACHE);
        if (pieces == null || pieces.stream().mapToInt(piece -> piece.length + 5).sum() > ChunkPayload.MOST_BYTES) {
            return packet;
        }
        PieceWriter writer = SENT_PIECES.computeIfAbsent(listener, player -> new SentPieces()).next();
        CustomPacketPayload.Type<ChunkPayload> type = ServerPlayNetworking.canSend(listener, ChunkPayload.IN_PIECES)
                ? ChunkPayload.IN_PIECES : ChunkPayload.FORMER_IN_PIECES;
        return packed(type, packet, listener.player.registryAccess(), output -> writer.write(pieces, output));
    }

    public static Packet<?> whole(ServerGamePacketListenerImpl listener, ClientboundLevelChunkWithLightPacket packet) {
        boolean isFormer = !ServerPlayNetworking.canSend(listener, ChunkPayload.WHOLE);
        SharedForm shared = formOf(packet);
        Packet<?> made = shared == null ? null : isFormer ? shared.formerWhole : shared.whole;
        if (made != null) {
            SENT.add();
            SHARED.add();
            return made;
        }
        List<byte[]> pieces = split(packet, listener.player.registryAccess(), NetworkRows.CHUNK_LINK);
        if (pieces == null || pieces.stream().mapToInt(piece -> piece.length + 5).sum() > ChunkPayload.MOST_BYTES) {
            return packet;
        }
        Packet<?> whole = packed(isFormer ? ChunkPayload.FORMER_WHOLE : ChunkPayload.WHOLE, packet, listener.player.registryAccess(), output -> PieceWriter.writeWhole(pieces, output));
        if (shared != null && whole instanceof ShareablePacket shareable) {
            shareable.lightwork$share(Sharing.CHUNKS);
            if (isFormer) {
                shared.formerWhole = whole;
            } else {
                shared.whole = whole;
            }
        }
        return whole;
    }

    /** Null if only one player gets the chunk. */
    private static @Nullable SharedForm formOf(ClientboundLevelChunkWithLightPacket packet) {
        SharedBytes shared = (Object) packet instanceof ShareablePacket shareable ? shareable.lightwork$sharedBytes() : null;
        return shared == null ? null : shared.form();
    }

    private static Packet<?> packed(CustomPacketPayload.Type<ChunkPayload> type, ClientboundLevelChunkWithLightPacket packet, RegistryAccess registries,
            Consumer<ByteBuf> write) {
        ByteBuf output = Unpooled.buffer(1 << 16);
        output.writeInt(packet.x());
        output.writeInt(packet.z());
        write.accept(output);
        byte[] form = ByteForm.take(output);
        SENT.add();
        if (Counter.isCounting()) {
            RegistryFriendlyByteBuf game = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(game, packet);
            GAME_BYTES.add(compressedSize(ByteBufUtil.getBytes(game)));
            OUR_BYTES.add(compressedSize(form));
        }
        return ServerPlayNetworking.createClientboundPacket(new ChunkPayload(type, form, RegistryFriendlyByteBuf.decorator(registries)));
    }

    private static @Nullable List<byte[]> split(ClientboundLevelChunkWithLightPacket packet, RegistryAccess registries, Optimization row) {
        SharedForm shared = formOf(packet);
        if (shared == null) {
            return splitAnew(packet, registries, row);
        }
        if (shared.pieces == null) {
            shared.pieces = splitAnew(packet, registries, row);
        }
        return shared.pieces;
    }

    private static @Nullable List<byte[]> splitAnew(ClientboundLevelChunkWithLightPacket packet, RegistryAccess registries, Optimization row) {
        RegistryFriendlyByteBuf blocks = new RegistryFriendlyByteBuf(Unpooled.buffer(1 << 16), registries);
        ByteBuf light = Unpooled.buffer(1 << 16);
        try {
            ClientboundLevelChunkPacketData.STREAM_CODEC.encode(blocks, packet.chunkData());
            ClientboundLightUpdatePacketData.STREAM_CODEC.encode(light, packet.lightData());
            List<byte[]> pieces = ChunkForm.split(blocks.duplicate(), light.duplicate());
            if (CheckMode.isOn()) {
                ByteBuf joined = Unpooled.buffer(1 << 16);
                ChunkForm.join(pieces, joined);
                ByteBuf expected = Unpooled.wrappedBuffer(blocks, light);
                CheckMode.compare(row, "a chunk in our form", joined, () -> expected);
                return row.isActive() ? pieces : null;
            }
            return pieces;
        } catch (RuntimeException problem) {
            LOGGER.warn("Couldn't put chunk {}, {} into a smaller form, so it is sent as always: {}", packet.x(), packet.z(), problem.toString());
            return null;
        }
    }

    private static int compressedSize(byte[] bytes) {
        Deflater deflater = new Deflater();
        deflater.setInput(bytes);
        deflater.finish();
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            deflater.deflate(buffer);
        }
        int size = deflater.getTotalOut();
        deflater.end();
        return size;
    }

    /** In the game, on the thread that reads from the server. Null if a piece is missing, which the server is then told. */
    public static @Nullable ClientboundLevelChunkWithLightPacket read(ChunkPayload payload, PacketListener listener,
            Consumer<MissingPiecePayload> askAgain) {
        ByteBuf input = Unpooled.wrappedBuffer(payload.form());
        int x = input.readInt();
        int z = input.readInt();
        List<byte[]> pieces;
        if (payload.isWhole()) {
            pieces = PieceReader.readWhole(input);
        } else {
            synchronized (READERS) {
                pieces = READERS.computeIfAbsent(listener, server -> new PieceReader(PieceMemory.BYTES)).read(input);
            }
        }
        if (pieces == null) {
            MISSING.add();
            askAgain.accept(new MissingPiecePayload(payload.missingType(), x, z));
            return null;
        }
        READ.add();
        RegistryFriendlyByteBuf packet = payload.registries().apply(Unpooled.buffer(1 << 16));
        packet.writeInt(x);
        packet.writeInt(z);
        ChunkForm.join(pieces, packet);
        return ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(packet);
    }

    private static void sendAgain(ServerPlayer player, MissingPiecePayload missing) {
        // Any game can send this, so what no chunk of ours can have led to is passed over without a word.
        SentPieces sent = SENT_PIECES.get(player.connection);
        boolean isFirst = sent != null && !sent.isLost();
        if (sent == null || !sent.lose()) {
            return;
        }
        if (isFirst) {
            LOGGER.warn("{} lacks a piece of chunk {}, {}, so its chunks are sent as always from now on", player.getPlainTextName(), missing.x(), missing.z());
        }
        LevelChunk chunk = player.level().getChunkSource().chunkMap.getChunkToSend(ChunkPos.pack(missing.x(), missing.z()));
        if (chunk != null && player.getChunkTrackingView().contains(missing.x(), missing.z())) {
            player.connection.chunkSender.markChunkPendingToSend(chunk);
        }
    }
}
