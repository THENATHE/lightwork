package com.thenathe.litelights.api;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

/**
 * Whether what the game is submitting right now gets a shape of its own when it is built, so that nobody builds it from the
 * boxes of its model instead. Only on the render thread.
 */
public final class ModelShapes {
    /** A model with layers that stand out from what is below them. The same for as long as the shape stays the same. */
    public interface Thick {
        /** Whether the body is in the model as well. Others may be drawn at exactly its depth. */
        boolean isWithBody();

        /** Whether the walls that look away from the camera are left out when the model is built now. */
        boolean isSeenFromOrigin();

        /**
         * Builds a part with all of its walls, whichever way they look. Those have {@code wallLight} for their light, and
         * everything else has 0. False if the part is made of its boxes.
         */
        boolean buildAll(ModelPart part, List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer output, int wallLight);
    }

    private static Function<RenderType, @Nullable Thick> submitted = renderType -> null;

    private ModelShapes() {
    }

    public static void setSource(Function<RenderType, @Nullable Thick> source) {
        submitted = source;
    }

    /** Null for a model that is made of its boxes. */
    public static @Nullable Thick submitted(RenderType renderType) {
        return submitted.apply(renderType);
    }
}
