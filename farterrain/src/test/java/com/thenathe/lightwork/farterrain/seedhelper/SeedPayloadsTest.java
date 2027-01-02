package com.thenathe.lightwork.farterrain.seedhelper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The seed helper's channels and file, which had LiteLights' name up to 2.2.3. */
class SeedPayloadsTest {
    @Test
    void theChannelsOf223AreStillKnown() {
        assertEquals("litelights:seed_request", SeedPayloads.Request.FORMER_TYPE.id().toString());
        assertEquals("litelights:seed_reply", SeedPayloads.Reply.FORMER_TYPE.id().toString());
        assertEquals("litelights:generation_rules", RulesPayload.FORMER_TYPE.id().toString());
        assertEquals("lightwork:seed_request", SeedPayloads.Request.TYPE.id().toString());
        assertEquals("lightwork:seed_reply", SeedPayloads.Reply.TYPE.id().toString());
        assertEquals("lightwork:generation_rules", RulesPayload.TYPE.id().toString());
    }

    @Test
    void aReplyGoesOutOnTheChannelsOfTheRequest() {
        for (var type : List.of(SeedPayloads.Request.TYPE, SeedPayloads.Request.FORMER_TYPE)) {
            ByteBuf buffer = Unpooled.buffer();
            var codec = SeedPayloads.Request.codec(type);
            codec.encode(buffer, new SeedPayloads.Request(type, 1, "minecraft:overworld"));
            SeedPayloads.Request request = codec.decode(buffer);
            assertSame(type, request.type());
            assertEquals("minecraft:overworld", request.dimension());
            assertEquals(type.id().getNamespace(), request.replyType().id().getNamespace());
        }
    }

    /** What is in the packets is the same on both channels, as 2.2.3 reads and writes it. */
    @Test
    void bothChannelsCarryTheSameBytes() {
        ByteBuf present = Unpooled.buffer();
        ByteBuf former = Unpooled.buffer();
        Map<String, String> fingerprint = Map.of("minecraft", "26.4");
        SeedPayloads.Reply.codec(SeedPayloads.Reply.TYPE).encode(present, new SeedPayloads.Reply(SeedPayloads.Reply.TYPE, 1, "", 42L, fingerprint));
        SeedPayloads.Reply.codec(SeedPayloads.Reply.FORMER_TYPE).encode(former, new SeedPayloads.Reply(SeedPayloads.Reply.FORMER_TYPE, 1, "", 42L, fingerprint));
        assertArrayEquals(bytes(present), bytes(former));
    }

    @Test
    void aServersSettingsMoveToTheFileOfToday(@TempDir Path folder) throws IOException {
        Path former = folder.resolve("litelights-seed-helper.json");
        Files.writeString(former, "{\"share\": \"operators\", \"players\": [], \"allowOfflineMode\": true}");
        Path file = SeedHelperServer.settingsFile(folder);
        assertEquals(folder.resolve("lightwork-seed-helper.json"), file);
        assertEquals("OPERATORS", SeedHelperServer.readSettings(file).share().name());
        assertEquals(false, Files.exists(former));
        assertEquals(file, SeedHelperServer.settingsFile(folder));
    }

    private static byte[] bytes(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }
}
