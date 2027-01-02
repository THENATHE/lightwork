package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.lightwork.api.ModelShapes;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import org.jspecify.annotations.Nullable;

/**
 * The corners of the parts of models, each before anything moved it. They are what the game, or a mod that builds models in its
 * place, makes of a part that stands at the origin, so they come in the same order.
 */
public final class ModelMeshes {
    /** Position, texture coordinates and which way its face looks: one of the six directions, or with {@link #SLANTED} the normal itself. */
    static final int CORNER_WORDS = 6;
    /** With ten bits for each part of the normal below it. */
    private static final int SLANTED = 1 << 31;
    /** The corner is of a wall that is left out if it looks away from the camera. */
    private static final int WALL = 1 << 30;
    /** What walls have for their light while they are read. */
    private static final int WALL_LIGHT = 1;
    /** Reloading resources makes new models, and the old ones stay in here until there are this many corners. */
    private static final int MOST_CORNERS = 1 << 20;

    /**
     * Where the corners of a part are. {@code meshes} is whose, and says if it is still the current one. {@code isInsideTexture}
     * is false for a part that relies on the texture starting over at its edges.
     */
    public record Mesh(ModelMeshes meshes, int firstCorner, int corners, boolean isUsable, boolean isInsideTexture) {
    }

    private int[] words = new int[1 << 14];
    /** Of parts with thick layers, by the shape and then by the part. */
    private final Map<ModelShapes.Thick, Map<ModelPart, Mesh>> thick = new IdentityHashMap<>();
    private int corners;

    boolean isFull() {
        return corners > MOST_CORNERS;
    }

    int[] words() {
        return words;
    }

    int corners() {
        return corners;
    }

    /** Whether this can say where all corners of a model are. Those with parts of another mod's own kind can't be told. */
    boolean canHold(Model<?> model, ModelShapes.@Nullable Thick shape) {
        for (ModelPart part : model.allParts()) {
            if (part.getClass() != ModelPart.class || !of(part, shape).isUsable) {
                return false;
            }
        }
        return true;
    }

    /** For models that {@link #canHold} is true for. */
    boolean isInsideTexture(Model<?> model) {
        for (ModelPart part : model.allParts()) {
            if (!of(part).isInsideTexture) {
                return false;
            }
        }
        return true;
    }

    Mesh of(ModelPart part, ModelShapes.@Nullable Thick shape) {
        if (shape == null) {
            return of(part);
        }
        Map<ModelPart, Mesh> meshes = thick.computeIfAbsent(shape, key -> new IdentityHashMap<>());
        Mesh mesh = meshes.get(part);
        if (mesh == null) {
            mesh = add((MeshedPart) (Object) part, part, shape);
            meshes.put(part, mesh);
        }
        return mesh;
    }

    private Mesh of(ModelPart part) {
        MeshedPart meshed = (MeshedPart) (Object) part;
        Mesh mesh = meshed.lightwork$mesh();
        if (mesh == null || mesh.meshes != this) {
            mesh = add(meshed, part, null);
            meshed.lightwork$setMesh(mesh);
        }
        return mesh;
    }

    private Mesh add(MeshedPart meshed, ModelPart part, ModelShapes.@Nullable Thick shape) {
        int first = corners;
        if (meshed.lightwork$cubes().isEmpty()) {
            return new Mesh(this, first, 0, true, true);
        }
        PoseStack.Pose origin = new PoseStack().last();
        try (ByteBufferBuilder memory = new ByteBufferBuilder(1 << 12)) {
            BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
            if (shape == null || !shape.buildAll(part, meshed.lightwork$cubes(), origin, builder, WALL_LIGHT)) {
                for (ModelPart.Cube cube : meshed.lightwork$cubes()) {
                    cube.compile(origin, builder, 0, 0, -1);
                }
            }
            MeshData mesh = builder.build();
            if (mesh == null) {
                return new Mesh(this, first, 0, true, true);
            }
            try (mesh) {
                if (!add(mesh.vertexBuffer(), mesh.drawState().vertexCount(), shape != null)) {
                    corners = first;
                    return new Mesh(this, first, 0, false, false);
                }
            }
        }
        return new Mesh(this, first, corners - first, true, isInsideTexture(first));
    }

    private boolean isInsideTexture(int first) {
        for (int corner = first; corner < corners; corner++) {
            float u = Float.intBitsToFloat(words[corner * CORNER_WORDS + 3]);
            float v = Float.intBitsToFloat(words[corner * CORNER_WORDS + 4]);
            if (!(u >= 0 && u <= 1 && v >= 0 && v <= 1)) {
                return false;
            }
        }
        return true;
    }

    private boolean add(ByteBuffer vertices, int count, boolean canBeSlanted) {
        words = words.length < (corners + count) * CORNER_WORDS ? Arrays.copyOf(words, Math.max(words.length * 2, (corners + count) * CORNER_WORDS)) : words;
        for (int i = 0; i < count; i++) {
            int vertex = vertices.position() + i * PosedModels.VERTEX_BYTES;
            int direction = directionOf(vertices.get(vertex + 32), vertices.get(vertex + 33), vertices.get(vertex + 34));
            if (direction < 0) {
                if (!canBeSlanted) {
                    return false;
                }
                direction = slanted(vertices.get(vertex + 32), vertices.get(vertex + 33), vertices.get(vertex + 34));
            }
            if (canBeSlanted && vertices.getInt(vertex + 28) == WALL_LIGHT) {
                direction |= WALL;
            }
            int word = corners * CORNER_WORDS;
            words[word] = vertices.getInt(vertex);
            words[word + 1] = vertices.getInt(vertex + 4);
            words[word + 2] = vertices.getInt(vertex + 8);
            words[word + 3] = vertices.getInt(vertex + 16);
            words[word + 4] = vertices.getInt(vertex + 20);
            words[word + 5] = direction;
            corners++;
        }
        return true;
    }

    /** The shader makes it as long as it should be. */
    static int slanted(int x, int y, int z) {
        return SLANTED | x & 0x3FF | (y & 0x3FF) << 10 | (z & 0x3FF) << 20;
    }

    /** The place of a normal in {@link PosedModels#DIRECTIONS}, or -1 for a slanted one. */
    private static int directionOf(int x, int y, int z) {
        if ((x != 0 ? 1 : 0) + (y != 0 ? 1 : 0) + (z != 0 ? 1 : 0) != 1) {
            return -1;
        }
        return x != 0 ? (x > 0 ? 0 : 1) : y != 0 ? (y > 0 ? 2 : 3) : z > 0 ? 4 : 5;
    }
}
