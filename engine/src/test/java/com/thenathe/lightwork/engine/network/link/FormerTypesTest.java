package com.thenathe.lightwork.engine.network.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A game or server with 2.2.3 knows the chunk link's packets by Headroom's name. */
class FormerTypesTest {
    @BeforeAll
    static void version() {
        SharedConstants.tryDetectVersion();
    }

    @Test
    void theNamesOf223AreStillKnown() {
        int protocol = SharedConstants.getProtocolVersion();
        assertEquals("headroom:chunk/" + protocol, ChunkPayload.FORMER_WHOLE.id().toString());
        assertEquals("headroom:chunk_pieces/" + protocol, ChunkPayload.FORMER_IN_PIECES.id().toString());
        assertEquals("headroom:missing_piece", MissingPiecePayload.FORMER_TYPE.id().toString());
        assertEquals("lightwork:chunk/" + protocol, ChunkPayload.WHOLE.id().toString());
        assertEquals(4, ChunkPayload.TYPES.size());
    }

    @Test
    void aMissingPieceIsAskedForByTheNameTheChunkCameWith() {
        for (var type : ChunkPayload.TYPES) {
            ChunkPayload chunk = new ChunkPayload(type, new byte[0], bytes -> null);
            boolean former = type.id().getNamespace().equals("headroom");
            assertSame(former ? MissingPiecePayload.FORMER_TYPE : MissingPiecePayload.TYPE, chunk.missingType());
        }
        assertTrue(new ChunkPayload(ChunkPayload.FORMER_WHOLE, new byte[0], bytes -> null).isWhole());
        assertFalse(new ChunkPayload(ChunkPayload.FORMER_IN_PIECES, new byte[0], bytes -> null).isWhole());
    }
}
