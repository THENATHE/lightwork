package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;
import net.minecraft.client.renderer.StagedVertexBuffer;

/** The vertices of one model by what they are drawn with, for comparing two ways of getting them (check mode). */
final class ModelBytes {
    private final Map<EntityBatch.Key, ByteArrayOutputStream> bytesByKey = new HashMap<>();

    void add(EntityBatch.Key key, StagedVertexBuffer.Draw draw, int firstVertex, int vertexCount) {
        ByteArrayOutputStream bytes = bytesByKey.computeIfAbsent(key, ignored -> new ByteArrayOutputStream());

        EntityBatch.read(draw, firstVertex, vertexCount, vertices -> {
            byte[] copy = new byte[vertices.remaining()];
            vertices.get(copy);
            clearPadding(copy, key.format());
            bytes.writeBytes(copy);
        });
    }

    /** A normal has three bytes, and the game leaves in the fourth what was there before. */
    private static void clearPadding(byte[] vertices, VertexFormat format) {
        VertexFormatElement normal = format.getElement("Normal");

        if (normal != null) {
            for (int padding = normal.offset() + 3; padding < vertices.length; padding += format.getVertexSize()) {
                vertices[padding] = 0;
            }
        }
    }

    boolean isSame(ModelBytes other) {
        return withoutEmpty().keySet().equals(other.withoutEmpty().keySet())
                && withoutEmpty().entrySet().stream().allMatch(entry -> Arrays.equals(entry.getValue(), other.bytesByKey.get(entry.getKey()).toByteArray()));
    }

    private Map<EntityBatch.Key, byte[]> withoutEmpty() {
        Map<EntityBatch.Key, byte[]> filled = new HashMap<>();
        bytesByKey.forEach((key, bytes) -> {
            if (bytes.size() > 0) {
                filled.put(key, bytes.toByteArray());
            }
        });
        return filled;
    }

    @Override
    public String toString() {
        StringJoiner text = new StringJoiner(", ", "[", "]");
        withoutEmpty().forEach((key, bytes) -> text.add(key.texture().texture().getLabel() + (key.isTranslucent() ? " blended " : " ")
                + bytes.length / key.format().getVertexSize() + " vertices, hash " + Integer.toHexString(Arrays.hashCode(bytes))));
        return text.toString();
    }
}
