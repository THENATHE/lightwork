package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.network.HiddenByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TrafficTest {
    private final EmbeddedChannel channel = new EmbeddedChannel();

    @AfterEach
    void close() {
        channel.finishAndReleaseAll();
        Traffic.takeLines(0);
    }

    @Test
    @DisplayName("each line has what went through since the one before, and quiet connections have none")
    void writesLines() {
        Traffic.watch(channel.pipeline(), PacketFlow.SERVERBOUND, false);
        channel.writeOutbound(Unpooled.buffer().writeZero(300));
        channel.writeInbound(Unpooled.buffer().writeZero(20));
        assertEquals(List.of("1.0," + TrafficMeter.NOBODY_YET + ",300,20,300,20"), Traffic.takeLines(1));
        assertEquals(List.of(), Traffic.takeLines(2));
        channel.writeOutbound(Unpooled.buffer().writeZero(5));
        assertEquals(List.of("3.0," + TrafficMeter.NOBODY_YET + ",5,0,305,20"), Traffic.takeLines(3));
        assertEquals(6, Traffic.HEADER.split(",").length);
    }

    @Test
    @DisplayName("a closed connection is written once more and then forgotten")
    void forgets() {
        Traffic.watch(channel.pipeline(), PacketFlow.CLIENTBOUND, false);
        channel.writeOutbound(Unpooled.buffer().writeZero(7));
        channel.finishAndReleaseAll();
        assertEquals(List.of("1.0," + TrafficMeter.THE_SERVER + ",7,0,7,0"), Traffic.takeLines(1));
        assertTrue(Traffic.meters().isEmpty());
    }

    @Test
    @DisplayName("in singleplayer only the server's end counts, with the bytes inside what is handed over")
    void countsInMemory() {
        Traffic.watch(channel.pipeline(), PacketFlow.CLIENTBOUND, true);
        assertTrue(Traffic.meters().isEmpty());
        assertEquals(12, TrafficMeter.size(new HiddenByteBuf(Unpooled.buffer().writeZero(12))));
        assertEquals(0, TrafficMeter.size("something else"));
    }
}
