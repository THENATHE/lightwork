package com.thenathe.lightwork.engine.network.share;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.HandlerNames;
import org.jspecify.annotations.Nullable;

/**
 * Two steps of a connection, right before and right after the one that compresses. The first lets a shared packet skip the
 * compression if another connection has done it, and the second picks up the result where nobody has. So it doesn't matter
 * whose compression it is, the game's or that of a mod such as Krypton.
 *
 * <p>They are put in when a connection sends its first shared packet. Everything here runs on the connection's own thread.
 */
final class SharedCompression {
    static final String BEFORE = "engine_share_compression";
    static final String AFTER = "engine_share_compressed";
    private static final AttributeKey<SharedCompression> KEY = AttributeKey.valueOf("lightwork:shared_compression");

    private record Held(Object message, ChannelPromise promise) {
    }

    /** What was just written, and comes to be compressed next. */
    private @Nullable SharedBytes next;
    private boolean isHolding;
    private final List<Held> held = new ArrayList<>();

    private final ChannelOutboundHandlerAdapter before = new ChannelOutboundHandlerAdapter() {
        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            SharedBytes shared = next;
            next = null;
            ChannelHandler compressor = shared == null ? null : context.pipeline().get(HandlerNames.COMPRESS);
            if (compressor == null || !(message instanceof ByteBuf input) || !shared.isIn(input)) {
                context.write(message, promise);
                return;
            }
            byte[] known = shared.compressOnce(compressor.getClass(), () -> compress(context, input, promise));
            ChannelHandlerContext further = context.pipeline().context(AFTER);
            if (known == null) {
                List<Held> results = List.copyOf(held);
                held.clear();
                results.forEach(result -> further.write(result.message(), result.promise()));
            } else {
                input.release();
                // a copy, as encryption may change the bytes where they are
                further.write(context.alloc().ioBuffer(known.length).writeBytes(known), promise);
            }
        }
    };

    private final ChannelOutboundHandlerAdapter after = new ChannelOutboundHandlerAdapter() {
        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            if (isHolding) {
                held.add(new Held(message, promise));
            } else {
                context.write(message, promise);
            }
        }
    };

    private SharedCompression() {
    }

    /** {@code shared} was written to the connection, and its bytes are what comes to be compressed next. */
    static void expect(Channel channel, SharedBytes shared) {
        SharedCompression steps = channel.attr(KEY).get();
        if (steps == null) {
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get(HandlerNames.COMPRESS) == null) {
                return;
            }
            steps = new SharedCompression();
            // what is sent goes through them from the last to the first
            pipeline.addAfter(HandlerNames.COMPRESS, BEFORE, steps.before);
            pipeline.addBefore(HandlerNames.COMPRESS, AFTER, steps.after);
            channel.attr(KEY).set(steps);
        }
        steps.next = shared;
    }

    /** Leaves in {@link #held} what comes out. The result is null if it isn't one buffer, or nothing has compressed the input. */
    private byte @Nullable [] compress(ChannelHandlerContext context, ByteBuf input, ChannelPromise promise) {
        isHolding = true;
        try {
            context.write(input, promise);
        } finally {
            isHolding = false;
        }
        return held.size() == 1 && held.getFirst().message() instanceof ByteBuf output && output != input ? ByteBufUtil.getBytes(output) : null;
    }
}
