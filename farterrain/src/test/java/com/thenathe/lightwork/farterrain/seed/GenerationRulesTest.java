package com.thenathe.lightwork.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.farterrain.seedhelper.RulesPayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A server's structure rules written, sent and read: the same on the other side, and read as far as possible from another version's. */
class GenerationRulesTest {
    private static GenerationRules vanilla;

    @BeforeAll
    static void load() {
        vanilla = GenerationRules.of(VanillaGenerationData.get().lookups());
    }

    @Test
    void vanillasRulesComeThroughThePacketWhole() throws IOException {
        byte[] packed = vanilla.pack();
        ByteBuf buffer = Unpooled.buffer();
        var codec = RulesPayload.codec(RulesPayload.TYPE);
        codec.encode(buffer, new RulesPayload(RulesPayload.TYPE, packed));
        GenerationRules read = GenerationRules.unpack(codec.decode(buffer).packed());
        assertEquals(0, buffer.readableBytes(), "the whole packet is read");
        assertEquals(vanilla.hash(), read.hash());
        assertEquals(vanilla.structureSets().toString(), read.structureSets().toString());
        assertEquals(vanilla.structureBiomes(), read.structureBiomes());
        assertTrue(vanilla.structureSets().has("minecraft:villages") && vanilla.structureSets().size() > 15, vanilla.toString());
        assertTrue(vanilla.structureBiomes().getAsJsonArray("minecraft:village_plains").toString().contains("minecraft:plains"), "biomes by id, no tags");
        assertTrue(vanilla.unreadable().isEmpty());
        System.out.println("Vanilla's structure rules: " + vanilla + ", " + packed.length + " bytes zipped");
        assertTrue(packed.length < 100_000, "bytes zipped: " + packed.length);
    }

    @Test
    void thePacketSaysItsFormatAndHashInside() throws IOException {
        JsonObject root = JsonParser.parseString(new String(new GZIPInputStream(new java.io.ByteArrayInputStream(vanilla.pack())).readAllBytes(),
            StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(Set.of("format", "hash", "structure_sets", "structure_biomes", "unreadable"), root.keySet(), "nothing else is sent");
        assertEquals(1, root.get("format").getAsInt());
        assertEquals(vanilla.hash(), root.get("hash").getAsString());
    }

    @Test
    void theHashIsOfTheRulesAlone() throws IOException {
        assertEquals(vanilla.hash(), GenerationRules.of(VanillaGenerationData.fresh().lookups()).hash(), "the same rules read twice");
        String one = "{\"structure_sets\": {\"a:x\": {\"structures\": [], \"placement\": {\"salt\": 1, \"spacing\": 2}}, \"a:y\": {}}, \"structure_biomes\": {}}";
        String otherOrder = "{\"format\": 9, \"structure_biomes\": {}, \"structure_sets\": {\"a:y\": {}, \"a:x\": {\"placement\": {\"spacing\": 2, \"salt\": 1}, \"structures\": []}}}";
        assertEquals(read(one).hash(), read(otherOrder).hash());
        assertNotEquals(read(one).hash(), read(one.replace("\"spacing\": 2", "\"spacing\": 3")).hash());
    }

    @Test
    void anotherFormatIsReadAsFarAsItGoes() throws IOException {
        GenerationRules newer = read("{\"format\": 7, \"structure_sets\": {\"a:x\": {}}, \"structure_biomes\": \"moved elsewhere\", \"dimensions\": [1, 2]}");
        assertEquals(1, newer.structureSets().size());
        assertNull(newer.structureBiomes());
        GenerationRules bare = read("{\"unreadable\": [\"a:x\", {}]}");
        assertNull(bare.structureSets());
        assertEquals(List.of("a:x"), List.copyOf(bare.unreadable()));
    }

    @Test
    void whatIsNoJsonObjectIsRefusedAsOne() throws IOException {
        assertThrows(IOException.class, () -> GenerationRules.unpack(new byte[] {1, 2, 3}));
        assertThrows(IOException.class, () -> GenerationRules.unpack(new byte[0]));
        byte[] cut = java.util.Arrays.copyOf(vanilla.pack(), 500);
        assertThrows(IOException.class, () -> GenerationRules.unpack(cut));
        assertThrows(IOException.class, () -> read("{\"structure_sets\": {"));
        assertThrows(IOException.class, () -> read("[1]"));
        ByteArrayOutputStream bomb = new ByteArrayOutputStream();
        try (OutputStream zip = new GZIPOutputStream(bomb)) {
            byte[] blanks = new byte[1 << 20];
            java.util.Arrays.fill(blanks, (byte) ' ');
            for (int i = 0; i < 33; i++) {
                zip.write(blanks);
            }
        }
        IOException tooLarge = assertThrows(IOException.class, () -> GenerationRules.unpack(bomb.toByteArray()));
        assertTrue(tooLarge.getMessage().contains("32 MiB"), tooLarge.getMessage());
    }

    static GenerationRules read(String json) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (OutputStream zip = new GZIPOutputStream(packed)) {
            zip.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return GenerationRules.unpack(packed.toByteArray());
    }
}
