package com.thenathe.headroom.entity;

import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.mixin.entity.BufferBuilderAccessor;
import com.thenathe.headroom.mixin.entity.DrawAccessor;
import com.thenathe.headroom.mixin.entity.StagedVertexBufferAccessor;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.jspecify.annotations.Nullable;

/**
 * Where in the game's vertex buffer the model of an entity or block entity is, so that shadows and lights can draw it again
 * without animating and building it a second time. Vertices are relative to the camera and not rotated.
 *
 * <p>Entities go by their render state. Whoever needs some of them {@linkplain #ask asks} before the game submits its
 * entities, and gets the {@linkplain #partsOf parts} once the game has built them, which is before the first render pass.
 * Only on the render thread.
 */
public final class DrawnModels {
    /** Vertices of one entity in a draw of the game's. A model can have several, with other textures or parts of its own. */
    public record Part(PreparedRenderType renderType, StagedVertexBuffer.Draw draw, int firstVertex, int vertexCount) {
    }

    /** One entity that was asked for. */
    public static final class Model {
        private final List<Part> parts = new ArrayList<>();
        /** For each part, what tells it from others on a sheet that they share, or null if its texture isn't on one. */
        private final List<@Nullable Object> textures = new ArrayList<>();
        private boolean isSubmitted;
        private boolean isIncomplete;

        private Model() {
        }
    }

    private static final Map<Object, Model> asked = new IdentityHashMap<>();
    private static @Nullable Consumer<StagedVertexBuffer> reader;
    private static boolean isReadInMainMemory;

    /** What the game is submitting at the moment. */
    private static @Nullable Model submitting;

    /** What the game is building at the moment, and into what. */
    private static @Nullable Model building;
    private static @Nullable StagedVertexBuffer buffer;
    private static StagedVertexBuffer.@Nullable Draw draw;
    private static @Nullable PreparedRenderType renderType;
    private static int firstVertex;

    private DrawnModels() {
    }

    /** Has the model of an entity remembered in this frame, unless the row is off. It is animated in this frame either way. */
    public static void ask(Object renderState) {
        AnimationThrottle.showExactly(renderState);
        if (EntityRows.SHARED_GEOMETRY.isActive()) {
            asked.put(renderState, new Model());
        }
    }

    /**
     * The parts of a model that was asked for, or null if the game didn't draw all of it. Empty for what has no model,
     * such as invisible entities.
     */
    public static @Nullable List<Part> partsOf(Object renderState) {
        Model model = asked.get(renderState);
        return model == null || !model.isSubmitted || model.isIncomplete ? null : model.parts;
    }

    /**
     * Sets who is told when all models of a frame are built and still in main memory, with the buffer they are in. Not
     * called in frames that nothing was asked for in.
     */
    public static void readWith(Consumer<StagedVertexBuffer> reader) {
        DrawnModels.reader = reader;
    }

    /** Whether somebody needs the vertices of what is asked for themselves, and not only the place on the graphics card. */
    public static void readInMainMemory(boolean isRead) {
        isReadInMainMemory = isRead;
    }

    static boolean isReadInMainMemory(Object renderState) {
        return (isReadInMainMemory || CheckMode.isOn()) && asked.containsKey(renderState);
    }

    /** Forgets what was asked for. */
    public static void endFrame() {
        asked.clear();
    }

    public static void startSubmitting(Object renderState) {
        submitting = asked.isEmpty() ? null : asked.get(renderState);
    }

    public static void endSubmitting() {
        if (submitting != null) {
            submitting.isSubmitted = true;
            submitting = null;
        }
    }

    /** For whatever leaves out a part of the entity that is being submitted because it can't be made out in the picture. */
    public static void leftSomethingOut() {
        if (submitting != null) {
            submitting.isIncomplete = true;
        }
    }

    public static @Nullable Model submitting() {
        return submitting;
    }

    /** Builds the submits, with those of each asked for model on their own. */
    public static <S extends SubmitNode> void build(List<S> submits, Consumer<List<S>> builder) {
        if (asked.isEmpty()) {
            builder.accept(submits);
            return;
        }
        int start = 0;
        while (start < submits.size()) {
            Model model = modelOf(submits.get(start));
            int end = start + 1;
            while (end < submits.size() && modelOf(submits.get(end)) == model) {
                end++;
            }
            building = model;
            try {
                builder.accept(submits.subList(start, end));
                endPart();
            } finally {
                building = null;
                draw = null;
            }
            start = end;
        }
    }

    private static @Nullable Model modelOf(SubmitNode submit) {
        return submit instanceof ModelSubmit owned ? owned.headroom$model() : null;
    }

    /** Whether a model is being built that was asked for, and not in this draw so far. */
    public static boolean isElsewhere(StagedVertexBuffer.Draw next) {
        return building != null && next != draw;
    }

    /** The game goes on in this draw. Has to come after the draw's builder was handed out, which finishes the one before. */
    public static void onDraw(StagedVertexBuffer buffer, StagedVertexBuffer.Draw next, PreparedRenderType nextType) {
        endPart();
        DrawnModels.buffer = buffer;
        draw = next;
        renderType = nextType;
        firstVertex = countVertices(buffer, next);
    }

    private static void endPart() {
        if (building == null || draw == null) {
            return;
        }
        int count = countVertices(buffer, draw) - firstVertex;
        if (count > 0) {
            addPart(building, new Part(renderType, draw, firstVertex, count), null);
        }
    }

    /**
     * The graphics card puts a model there after the upload, see {@link MobInstancing}. {@code texture} is only for those
     * that share a sheet with others.
     */
    static void addPosed(PreparedRenderType renderType, StagedVertexBuffer.Draw draw, int firstVertex, int vertexCount, @Nullable Object texture) {
        if (building != null && vertexCount > 0) {
            addPart(building, new Part(renderType, draw, firstVertex, vertexCount), texture);
        }
    }

    /**
     * Joins it with the part before if they are next to each other, as with items that switch between two textures. Not if
     * they only share a sheet, as those can be layers in the same place, and lights ask for each of these.
     */
    private static void addPart(Model model, Part added, @Nullable Object texture) {
        List<Part> parts = model.parts;
        for (int i = parts.size() - 1; i >= 0; i--) {
            Part part = parts.get(i);
            if (part.draw == added.draw && part.firstVertex + part.vertexCount == added.firstVertex && model.textures.get(i) == texture) {
                parts.set(i, new Part(part.renderType, part.draw, part.firstVertex, part.vertexCount + added.vertexCount));
                return;
            }
        }
        parts.add(added);
        model.textures.add(texture);
    }

    private static int countVertices(StagedVertexBuffer buffer, StagedVertexBuffer.Draw draw) {
        int finished = ((DrawAccessor) draw).headroom$vertexCount();
        StagedVertexBufferAccessor staged = (StagedVertexBufferAccessor) buffer;
        BufferBuilder current = staged.headroom$lastBuildingDraw() == draw ? staged.headroom$lastVertexBuilder() : null;
        return current == null ? finished : finished + ((BufferBuilderAccessor) current).headroom$vertices();
    }

    /** All models of a frame are built, and the next step moves them to the graphics card. */
    public static void beforeUpload(StagedVertexBuffer buffer) {
        if (reader != null && !asked.isEmpty()) {
            reader.accept(buffer);
        }
    }
}
