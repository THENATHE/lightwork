package com.thenathe.lightwork.engine.network.link;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SentPiecesTest {
    @Test
    @DisplayName("a game that was sent no pieces can't lack one")
    void nothingSent() {
        SentPieces sent = new SentPieces();
        assertFalse(sent.lose());
        assertFalse(sent.isLost());
    }

    @Test
    @DisplayName("chunks that were on their way are sent again as well, and none after those")
    void asManyAsWereSent() {
        SentPieces sent = new SentPieces();
        sent.next();
        sent.next();
        sent.next();
        assertTrue(sent.lose());
        assertTrue(sent.isLost());
        assertTrue(sent.lose());
        assertTrue(sent.lose());
        assertFalse(sent.lose());
        assertTrue(sent.isLost());
    }
}
