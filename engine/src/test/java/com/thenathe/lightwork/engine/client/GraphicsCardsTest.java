package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.thenathe.lightwork.engine.client.GraphicsCards.Card;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GraphicsCardsTest {
    private static final Card SMALL = new Card("Built in", false);
    private static final Card LARGE = new Card("Card", true);

    @Test
    @DisplayName("only a faster card that the game doesn't use is worth a hint")
    void unused() {
        assertEquals("Card", GraphicsCards.unused(List.of(SMALL, LARGE), "Built in"));
        assertNull(GraphicsCards.unused(List.of(SMALL, LARGE), "Card"));
        assertNull(GraphicsCards.unused(List.of(SMALL), "Built in"));
        assertNull(GraphicsCards.unused(List.of(LARGE, LARGE), "Card"));
    }
}
