package com.thenathe.headroom.entity;

import java.util.Collection;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.jspecify.annotations.Nullable;

/** A part of a model that knows where its corners are in {@link ModelMeshes}. */
public interface MeshedPart {
    List<ModelPart.Cube> headroom$cubes();

    Collection<ModelPart> headroom$children();

    ModelMeshes.@Nullable Mesh headroom$mesh();

    void headroom$setMesh(ModelMeshes.Mesh mesh);
}
