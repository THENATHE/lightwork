package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MeshedPart;
import com.thenathe.headroom.entity.ModelMeshes;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ModelPart.class)
abstract class PosedPartMixin implements MeshedPart {
    @Shadow
    @Final
    private List<ModelPart.Cube> cubes;

    @Shadow
    @Final
    private Map<String, ModelPart> children;

    @Unique
    private ModelMeshes.@Nullable Mesh headroom$mesh;

    @Override
    public List<ModelPart.Cube> headroom$cubes() {
        return cubes;
    }

    @Override
    public Collection<ModelPart> headroom$children() {
        return children.values();
    }

    @Override
    public ModelMeshes.@Nullable Mesh headroom$mesh() {
        return headroom$mesh;
    }

    @Override
    public void headroom$setMesh(ModelMeshes.Mesh mesh) {
        headroom$mesh = mesh;
    }
}
