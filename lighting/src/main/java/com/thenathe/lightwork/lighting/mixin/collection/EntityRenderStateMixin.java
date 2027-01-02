package com.thenathe.lightwork.lighting.mixin.collection;

import com.thenathe.lightwork.lighting.ext.EntityRenderStateExt;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public class EntityRenderStateMixin implements EntityRenderStateExt {
    @Unique
    private int lightwork$entityId = -1;

    @Override
    public int lightwork$getEntityId() {
        return lightwork$entityId;
    }

    @Override
    public void lightwork$setEntityId(int id) {
        lightwork$entityId = id;
    }
}
