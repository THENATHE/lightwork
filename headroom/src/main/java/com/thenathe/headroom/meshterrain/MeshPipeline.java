package com.thenathe.headroom.meshterrain;

/**
 * Vulkan's pipeline and its layout.
 *
 * @param isHiddenByCloser whether nothing is drawn where something closer was drawn before
 */
public record MeshPipeline(long handle, long layout, boolean isHiddenByCloser) {
}
