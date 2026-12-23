package com.thenathe.vibrancyvulkanized.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TerrainShaderTest {
    private final Identifier replaced = Identifier.fromNamespaceAndPath("othermod", "sodium/block_layer_opaque");

    @AfterEach
    void reset() {
        TerrainShader.follow(List.of());
        TerrainShader.setBroken(false);
    }

    @Test
    @DisplayName("a shader that didn't work is a reason of its own")
    void brokenShaderIsAReason() {
        TerrainShader.setBroken(true);
        assertNull(TerrainShader.owner());
        assertNotNull(TerrainShader.unavailableReason());
    }

    @Test
    @DisplayName("one replaced shader is enough to name its mod")
    void oneReplacedShaderNamesItsMod() {
        TerrainShader.follow(List.of(TerrainShader.SODIUM, replaced));
        assertEquals("othermod", TerrainShader.owner());
    }

    @Test
    @DisplayName("LiteLights' shader has a place for the effects")
    void effectsWorkInLiteLightsShader() {
        TerrainShader.follow(List.of(TerrainShader.LITELIGHTS, TerrainShader.LITELIGHTS));
        assertNull(TerrainShader.owner());
        assertNull(TerrainShader.unavailableReason());
    }

    @Test
    @DisplayName("the effects come back with Sodium's shader")
    void effectsComeBackWithSodiumsShader() {
        TerrainShader.follow(List.of(replaced, replaced));
        TerrainShader.follow(List.of(TerrainShader.SODIUM, TerrainShader.SODIUM));
        assertNull(TerrainShader.owner());
        assertNull(TerrainShader.unavailableReason());
    }
}
