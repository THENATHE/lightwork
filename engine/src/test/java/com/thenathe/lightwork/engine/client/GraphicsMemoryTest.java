package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GraphicsMemoryTest {
    @Test
    @DisplayName("the size of a texture counts its layers and smaller sizes")
    void measuresTextures() {
        assertEquals(64 * 32 * 4, GraphicsMemory.bytes(64, 32, 1, 1, 4));
        assertEquals((8 * 2 + 4 + 2 + 1) * 6 * 2, GraphicsMemory.bytes(8, 2, 6, 4, 2));
    }

    @Test
    @DisplayName("the mod's own labels have a line each, everything else shares one")
    void groupsLabels() {
        assertEquals("Lightwork far terrain quads", GraphicsMemory.part("Lightwork far terrain quads", "game.buffers"));
        assertEquals("Light tint maps", GraphicsMemory.part("Light tint maps / Depth", "game.textures"));
        assertEquals("game.buffers", GraphicsMemory.part("Chunk section 3, 4", "game.buffers"));
        assertEquals("game.textures", GraphicsMemory.part("", "game.textures"));
    }
}
