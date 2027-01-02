package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BacklogTest {
    @Test
    @DisplayName("only counts what the connection hasn't taken yet")
    void counts() {
        EmbeddedChannel channel = new EmbeddedChannel();
        assertFalse(Backlog.isOver(channel, 100_000));
        // nothing leaves before a flush
        channel.write(Unpooled.buffer().writeZero(90_000));
        assertFalse(Backlog.isOver(channel, 100_000));
        channel.write(Unpooled.buffer().writeZero(90_000));
        assertTrue(Backlog.isOver(channel, 100_000));
        channel.flush();
        assertFalse(Backlog.isOver(channel, 100_000));
        assertFalse(Backlog.isOver(null, 0));
    }
}
