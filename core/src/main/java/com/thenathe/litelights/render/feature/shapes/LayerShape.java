package com.thenathe.litelights.render.feature.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.litelights.api.ModelShapes;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import org.jspecify.annotations.Nullable;

/**
 * How the parts of a model are drawn when one texture on them has thickness. What is worked out for a box is kept for as
 * long as the shape is, and the shape until the resource packs are loaded again.
 */
public final class LayerShape implements ModelShapes.Thick {
    private final TexelMask mask;
    private final float thickness;
    /** The parts that are layers. Null if all of the model is one. */
    private final @Nullable Set<ModelPart> layerParts;
    private final Map<ModelPart.Cube, Optional<LayerMesh>> meshes = new IdentityHashMap<>();

    LayerShape(TexelMask mask, float thickness, @Nullable Set<ModelPart> layerParts) {
        this.mask = mask;
        this.thickness = thickness;
        this.layerParts = layerParts;
    }

    @Override
    public boolean isWithBody() {
        return layerParts != null;
    }

    @Override
    public boolean isSeenFromOrigin() {
        return LayerShapes.isInLevel();
    }

    @Override
    public boolean buildAll(ModelPart part, List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer output, int wallLight) {
        if (layerParts != null && !layerParts.contains(part)) {
            return false;
        }
        for (ModelPart.Cube cube : cubes) {
            LayerMesh mesh = meshOf(cube);
            if (mesh == null) {
                cube.compile(pose, output, 0, 0, -1);
            } else {
                mesh.write(pose, output, 0, wallLight, 0, -1, false);
            }
        }
        return true;
    }

    private @Nullable LayerMesh meshOf(ModelPart.Cube cube) {
        return meshes.computeIfAbsent(cube, box -> Optional.ofNullable(LayerMesh.of(box, mask, thickness))).orElse(null);
    }

    /** Draws the boxes of a part, but not of the parts on it. False if they are drawn as the game does it. */
    public boolean draw(ModelPart part, List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer output, int light, int overlay, int color) {
        if (layerParts != null && !layerParts.contains(part)) {
            return false;
        }
        for (ModelPart.Cube cube : cubes) {
            LayerMesh mesh = meshOf(cube);
            if (mesh == null) {
                cube.compile(pose, output, light, overlay, color);
            } else {
                mesh.write(pose, output, light, light, overlay, color, isSeenFromOrigin());
            }
        }
        return true;
    }
}
