package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.ModelShapes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * What the graphics card needs to put the models of a frame into the game's vertex buffer: for every part of every mob where it
 * stands, and which corners it has. The processor then writes {@value #PART_WORDS} numbers for a part and not nine for each of
 * its corners.
 */
final class PosedModels {
    /** Three rows of the matrix, six normals, corners from, how many, vertices from, colour, overlay, light, texture from and size. */
    static final int PART_WORDS = 28;
    /** Of {@code DefaultVertexFormat.ENTITY}. */
    static final int VERTEX_BYTES = 36;
    /** What one group of the shader does. A part with more corners is several. */
    static final int MOST_CORNERS = 64;
    /** Along with how many corners a part has: walls of thick layers that look away from the camera are nowhere to be seen. */
    private static final int NO_HIDDEN_WALLS = 1 << 31;
    static final float[][] DIRECTIONS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Vertices that belong next to each other in one of the game's draws. */
    static final class Run {
        final StagedVertexBuffer.Draw draw;
        final int firstInDraw;
        final int first;
        int count;

        private Run(StagedVertexBuffer.Draw draw, int firstInDraw, int first) {
            this.draw = draw;
            this.firstInDraw = firstInDraw;
            this.first = first;
        }
    }

    private int[] words = new int[PART_WORDS * 256];
    private int parts;
    private int vertices;
    private final List<Run> runs = new ArrayList<>();
    private final Vector3f normal = new Vector3f();

    int[] words() {
        return words;
    }

    int parts() {
        return parts;
    }

    int vertices() {
        return vertices;
    }

    List<Run> runs() {
        return runs;
    }

    void clear() {
        parts = 0;
        vertices = 0;
        runs.clear();
    }

    /**
     * Adds a model whose parts stand as they are to be drawn, with {@code pose} as where it is. The vertices go to {@code draw},
     * from {@code firstInDraw} on. Returns how many there are.
     */
    int add(ModelMeshes meshes, ModelPart root, ModelShapes.@Nullable Thick shape, PoseStack pose, StagedVertexBuffer.Draw draw, int firstInDraw, int light, int overlay, int color,
            TextureArea texture) {
        int first = vertices;
        addPart(meshes, root, shape, pose, light, overlay, ARGB.toABGR(color), texture);
        int added = vertices - first;
        if (added > 0) {
            Run last = runs.isEmpty() ? null : runs.getLast();
            if (last == null || last.draw != draw || last.firstInDraw + last.count != firstInDraw) {
                last = new Run(draw, firstInDraw, first);
                runs.add(last);
            }
            last.count += added;
        }
        return added;
    }

    /** Goes through the parts like {@link ModelPart#render}. */
    private void addPart(ModelMeshes meshes, ModelPart part, ModelShapes.@Nullable Thick shape, PoseStack pose, int light, int overlay, int color,
            TextureArea texture) {
        MeshedPart meshed = (MeshedPart) (Object) part;
        if (!part.visible || meshed.lightwork$cubes().isEmpty() && meshed.lightwork$children().isEmpty()) {
            return;
        }
        pose.pushPose();
        part.translateAndRotate(pose);
        if (!part.skipDraw) {
            ModelMeshes.Mesh mesh = meshes.of(part, shape);
            int walls = shape != null && shape.isSeenFromOrigin() ? NO_HIDDEN_WALLS : 0;
            for (int done = 0; done < mesh.corners(); done += MOST_CORNERS) {
                write(pose.last(), mesh.firstCorner() + done, Math.min(MOST_CORNERS, mesh.corners() - done), walls, light, overlay, color, texture);
            }
        }
        for (ModelPart child : meshed.lightwork$children()) {
            addPart(meshes, child, shape, pose, light, overlay, color, texture);
        }
        pose.popPose();
    }

    private void write(PoseStack.Pose pose, int firstCorner, int count, int flags, int light, int overlay, int color, TextureArea texture) {
        int at = parts * PART_WORDS;
        if (words.length < at + PART_WORDS) {
            words = Arrays.copyOf(words, words.length * 2);
        }
        Matrix4f matrix = pose.pose();
        at = put(at, matrix.m00(), matrix.m10(), matrix.m20(), matrix.m30());
        at = put(at, matrix.m01(), matrix.m11(), matrix.m21(), matrix.m31());
        at = put(at, matrix.m02(), matrix.m12(), matrix.m22(), matrix.m32());
        for (float[] direction : DIRECTIONS) {
            words[at++] = pack(pose.transformNormal(direction[0], direction[1], direction[2], normal));
        }
        words[at++] = firstCorner;
        words[at++] = count | flags;
        words[at++] = vertices;
        words[at++] = color;
        words[at++] = overlay;
        words[at++] = light;
        put(at, texture.u(), texture.width(), texture.v(), texture.height());
        parts++;
        vertices += count;
    }

    private int put(int at, float first, float second, float third, float fourth) {
        words[at] = Float.floatToRawIntBits(first);
        words[at + 1] = Float.floatToRawIntBits(second);
        words[at + 2] = Float.floatToRawIntBits(third);
        words[at + 3] = Float.floatToRawIntBits(fourth);
        return at + 4;
    }

    /** As the game's {@code BufferBuilder} does it. */
    private static int pack(Vector3f normal) {
        return pack(normal.x) | pack(normal.y) << 8 | pack(normal.z) << 16;
    }

    private static int pack(float part) {
        return (int) (Math.clamp(part, -1, 1) * 127) & 0xFF;
    }
}
