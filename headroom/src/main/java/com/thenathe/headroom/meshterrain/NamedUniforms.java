package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.api.RenderPassBackend;
import java.util.Map;

/** What was bound to the game's render pass so far, by the names in the shaders. */
public interface NamedUniforms {
    RenderPassBackend headroom$backend();

    Map<String, Object> headroom$uniforms();
}
