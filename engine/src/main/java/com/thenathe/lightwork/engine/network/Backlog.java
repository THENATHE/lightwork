package com.thenathe.lightwork.engine.network;

import io.netty.channel.Channel;
import io.netty.channel.local.LocalAddress;
import org.jspecify.annotations.Nullable;

/** How much is waiting inside the server for a player's connection to take it. */
public final class Backlog {
    /** About what a slow connection of 5 megabits takes in a third of a second. */
    public static final long CHUNKS_WAIT_FROM = 192 << 10;
    /** Particles are only worth something at once. */
    public static final long PARTICLES_STOP_FROM = 96 << 10;

    private Backlog() {
    }

    /** A closed connection has none, and neither does the player in the same game. */
    public static boolean isOver(@Nullable Channel channel, long bytes) {
        if (channel == null || channel.isWritable() || channel.remoteAddress() instanceof LocalAddress) {
            return false;
        }
        return channel.bytesBeforeWritable() + channel.config().getWriteBufferLowWaterMark() >= bytes;
    }
}
