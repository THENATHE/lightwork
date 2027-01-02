package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.engine.entity.MeshedPart;
import com.thenathe.lightwork.engine.entity.ModelMeshes;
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
    private ModelMeshes.@Nullable Mesh lightwork$mesh;

    @Override
    public List<ModelPart.Cube> lightwork$cubes() {
        return cubes;
    }

    @Override
    public Collection<ModelPart> lightwork$children() {
        return children.values();
    }

    @Override
    public ModelMeshes.@Nullable Mesh lightwork$mesh() {
        return lightwork$mesh;
    }

    @Override
    public void lightwork$setMesh(ModelMeshes.Mesh mesh) {
        lightwork$mesh = mesh;
    }
}
