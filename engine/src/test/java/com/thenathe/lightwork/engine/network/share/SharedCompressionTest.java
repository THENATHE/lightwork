package com.thenathe.lightwork.engine.network.share;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.MessageToByteEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.CompressionEncoder;
import net.minecraft.network.HandlerNames;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SharedCompressionTest {
    private static final int THRESHOLD = 256;
    private static final byte[] CHUNK = bytes(60_000);

    private final AtomicInteger written = new AtomicInteger();
    private final AtomicInteger compressed = new AtomicInteger();

    private static byte[] bytes(int size) {
        Random random = new Random(size);
        byte[] bytes = new byte[size];
        for (int index = 0; index < size; index++) {
            bytes[index] = (byte) random.nextInt(5);
        }
        return bytes;
    }

    /** Stands for the game's step that writes packets. */
    private final class Writer extends MessageToByteEncoder<SharedBytes> {
        private final byte[] content;

        private Writer(byte[] content) {
            this.content = content;
        }

        @Override
        protected void encode(ChannelHandlerContext context, SharedBytes shared, ByteBuf output) {
            shared.write(context.channel(), output, buffer -> {
                written.incrementAndGet();
                buffer.writeBytes(content);
            });
        }
    }

    /** One like a mod's, which is no {@link CompressionEncoder}. */
    private final class OtherCompressor extends MessageToByteEncoder<ByteBuf> {
        @Override
        protected void encode(ChannelHandlerContext context, ByteBuf input, ByteBuf output) {
            compressed.incrementAndGet();
            output.writeByte(input.readableBytes() % 100);
            input.skipBytes(input.readableBytes());
        }
    }

    private EmbeddedChannel connection(byte[] content, boolean isOther) {
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast(HandlerNames.ENCODER, new Writer(content));
        channel.pipeline().addBefore(HandlerNames.ENCODER, HandlerNames.COMPRESS, isOther ? new OtherCompressor() : new CompressionEncoder(THRESHOLD) {
            @Override
            protected void encode(ChannelHandlerContext context, ByteBuf input, ByteBuf output) {
                compressed.incrementAndGet();
                super.encode(context, input, output);
            }
        });
        return channel;
    }

    private static byte[] send(EmbeddedChannel channel, SharedBytes packet) {
        assertTrue(channel.writeOutbound(packet));
        ByteBuf output = channel.readOutbound();
        byte[] bytes = ByteBufUtil.getBytes(output);
        output.release();
        assertEquals(0, channel.outboundMessages().size());
        return bytes;
    }

    @Test
    @DisplayName("three players, one compression, the same bytes")
    void compressesOnce() {
        SharedBytes packet = new SharedBytes(Sharing.CHUNKS);
        byte[] first = send(connection(CHUNK, false), packet);
        assertArrayEquals(first, send(connection(CHUNK, false), packet));
        assertArrayEquals(first, send(connection(CHUNK, false), packet));
        assertTrue(first.length < CHUNK.length / 2);
        assertEquals(1, written.get());
        assertEquals(1, compressed.get());
    }

    @Test
    @DisplayName("a small packet goes out as the game sends it")
    void leavesSmallOnes() {
        SharedBytes packet = new SharedBytes(Sharing.ENTITIES);
        for (int player = 0; player < 2; player++) {
            byte[] sent = send(connection(new byte[] {4, 5}, false), packet);
            assertArrayEquals(new byte[] {0, 4, 5}, sent);
        }
    }

    @Test
    @DisplayName("the compressor of a mod is used once as well, and never mixed with the game's")
    void worksWithOthers() {
        SharedBytes packet = new SharedBytes(Sharing.CHUNKS);
        for (int player = 0; player < 3; player++) {
            assertArrayEquals(new byte[] {(byte) (CHUNK.length % 100)}, send(connection(CHUNK, true), packet));
        }
        assertEquals(1, compressed.get());
        assertTrue(send(connection(CHUNK, false), packet).length > 1000);
        assertEquals(2, compressed.get());
    }

    @Test
    @DisplayName("nothing is kept of a connection whose compression is somewhere else by now")
    void noticesMissingCompression() {
        SharedBytes first = new SharedBytes(Sharing.CHUNKS);
        EmbeddedChannel channel = connection(CHUNK, false);
        send(channel, first);
        channel.pipeline().remove(HandlerNames.COMPRESS);
        channel.pipeline().addFirst(HandlerNames.COMPRESS, new OtherCompressor());
        SharedBytes second = new SharedBytes(Sharing.CHUNKS);
        assertEquals(1, send(channel, second).length);
        assertTrue(send(connection(CHUNK, false), second).length > 1000);
        channel.pipeline().remove(HandlerNames.COMPRESS);
        assertArrayEquals(CHUNK, send(channel, new SharedBytes(Sharing.CHUNKS)));
    }

    @Test
    @DisplayName("connections that arrive together wait for one of them")
    void waitsForTheFirst() throws Exception {
        int connections = 8;
        for (int round = 0; round < 50; round++) {
            written.set(0);
            compressed.set(0);
            SharedBytes packet = new SharedBytes(Sharing.CHUNKS);
            CyclicBarrier start = new CyclicBarrier(connections);
            List<byte[]> sent = new ArrayList<>();
            List<Thread> threads = new ArrayList<>();
            for (int index = 0; index < connections; index++) {
                threads.add(Thread.ofPlatform().start(() -> {
                    EmbeddedChannel channel = connection(CHUNK, false);
                    try {
                        start.await();
                    } catch (Exception problem) {
                        throw new IllegalStateException(problem);
                    }
                    byte[] bytes = send(channel, packet);
                    synchronized (sent) {
                        sent.add(bytes);
                    }
                }));
            }
            for (Thread thread : threads) {
                thread.join();
            }
            assertEquals(connections, sent.size());
            sent.forEach(bytes -> assertArrayEquals(sent.getFirst(), bytes));
            assertEquals(1, written.get());
            assertEquals(1, compressed.get());
        }
    }
}
