package com.thenathe.lightwork.lighting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.lighting.render.EntityBatch;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Models in one batch are drawn with the same state, so whatever makes a difference to that has to be in the key. */
class EntityBatchKeyTest {
    private final VertexFormat format = VertexFormat.builder(0).addAttribute("Position", GpuFormat.RGB32_FLOAT).build();
    private final VertexFormat otherFormat = VertexFormat.builder(0).addAttribute("UV0", GpuFormat.RG32_FLOAT).build();
    private final GpuTextureView texture = stub(GpuTextureView.class);
    private final GpuSampler sampler = stub(GpuSampler.class);

    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(EntityBatchKeyTest.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> switch (method.getName()) {
            case "equals" -> proxy == arguments[0];
            case "hashCode" -> System.identityHashCode(proxy);
            default -> throw new UnsupportedOperationException(method.getName());
        }));
    }

    @Test
    @DisplayName("parts of different models share a batch")
    void partsOfDifferentModelsShareABatch() {
        EntityBatch.Key key = new EntityBatch.Key(format, texture, sampler, true, false);
        EntityBatch.Key same = new EntityBatch.Key(format, texture, sampler, true, false);

        assertEquals(key, same);
        assertEquals(key.hashCode(), same.hashCode());
    }

    @Test
    @DisplayName("nothing that is drawn differently shares a batch")
    void nothingDrawnDifferentlySharesABatch() {
        EntityBatch.Key key = new EntityBatch.Key(format, texture, sampler, true, false);

        assertNotEquals(key, new EntityBatch.Key(otherFormat, texture, sampler, true, false));
        assertNotEquals(key, new EntityBatch.Key(format, stub(GpuTextureView.class), sampler, true, false));
        assertNotEquals(key, new EntityBatch.Key(format, texture, stub(GpuSampler.class), true, false));
        assertNotEquals(key, new EntityBatch.Key(format, texture, sampler, false, false));
        assertNotEquals(key, new EntityBatch.Key(format, texture, sampler, true, true));
        assertNotEquals(key, new EntityBatch.Key(format, texture, sampler, true, false, true, EntityBatch.Layers.NONE));
        assertNotEquals(key, new EntityBatch.Key(format, texture, sampler, true, false, false, EntityBatch.Layers.STACKED));
        assertNotEquals(
                new EntityBatch.Key(format, texture, sampler, true, false, false, EntityBatch.Layers.PAINTED),
                new EntityBatch.Key(format, texture, sampler, true, false, false, EntityBatch.Layers.STACKED));
    }

    @Test
    @DisplayName("shaders know layers by the same numbers")
    void shadersKnowLayersByTheSameNumbers() throws IOException {
        String shader;

        try (InputStream file = EntityBatch.class.getResourceAsStream("/assets/lightwork/shaders/include/entity_layers.glsl")) {
            shader = new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertEquals(0, EntityBatch.Layers.NONE.ordinal());
        assertTrue(shader.contains("LAYERS_STACKED = " + EntityBatch.Layers.STACKED.ordinal() + ".0;"));
        assertTrue(shader.contains("LAYERS_PAINTED = " + EntityBatch.Layers.PAINTED.ordinal() + ".0;"));
    }
}
