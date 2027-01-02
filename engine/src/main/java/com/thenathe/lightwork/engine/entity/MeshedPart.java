package com.thenathe.lightwork.engine.entity;

import java.util.Collection;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.jspecify.annotations.Nullable;

/** A part of a model that knows where its corners are in {@link ModelMeshes}. */
public interface MeshedPart {
    List<ModelPart.Cube> lightwork$cubes();

    Collection<ModelPart> lightwork$children();

    ModelMeshes.@Nullable Mesh lightwork$mesh();

    void lightwork$setMesh(ModelMeshes.Mesh mesh);
}
