package com.thenathe.litelights.render.pipeline;

import com.mojang.renderpearl.api.textures.GpuTexture;

/**
 * What the game's render pass tells about itself (mixed into FrontendRenderPass): whether a texture is
 * one of its attachments, and whether anything was drawn. Since 26.4 a pass refuses to sample a texture
 * it draws into, so LiteLights' default bindings leave those out (see
 * {@link GuardedRenderPass#forDefaultBindings}).
 */
public interface AttachmentAwarePass {
    boolean litelights$drawsInto(GpuTexture texture);

    /** Whether nothing was drawn so far, for a pass with a single subpass: each draw needs a pipeline first. */
    boolean litelights$drewNothing();
}
