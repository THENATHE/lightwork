package com.thenathe.lightwork.render.pipeline;

import com.mojang.renderpearl.api.textures.GpuTexture;

/**
 * What the game's render pass tells about itself (mixed into FrontendRenderPass): whether a texture is
 * one of its attachments, and whether anything was drawn. Since 26.4 a pass refuses to sample a texture
 * it draws into, so Lightwork's default bindings leave those out (see
 * {@link GuardedRenderPass#forDefaultBindings}).
 */
public interface AttachmentAwarePass {
    boolean lightwork$drawsInto(GpuTexture texture);

    /** Whether nothing was drawn so far, for a pass with a single subpass: each draw needs a pipeline first. */
    boolean lightwork$drewNothing();
}
