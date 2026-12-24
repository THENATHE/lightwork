package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.api.RenderPassBackend;

/** The game's render pass as everyone uses it, which has the one of the graphics API behind it. */
public interface BackedPass {
    RenderPassBackend headroom$backend();
}
