package com.thenathe.lightwork.lighting.ext;

public interface EntityRenderStateExt {
    /** -1 if the state doesn't belong to an entity in the level. */
    int lightwork$getEntityId();

    void lightwork$setEntityId(int id);
}
