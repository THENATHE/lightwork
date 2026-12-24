package com.thenathe.litelights.render.hdr;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Render pass layouts name the formats they draw into, and the game's, Sodium's and Lightwork's say
 * RGBA8 for the picture. While HDR draws it in half floats this gives the same layout with that one
 * attachment changed. Pipelines are compiled for the layout of the pass they are used in, so they
 * follow by themselves.
 */
public final class FloatLayouts {
    private static final Map<Changed, RenderPassLayout> CHANGED = new HashMap<>();

    private record Changed(RenderPassLayout layout, int attachment) {
    }

    private FloatLayouts() {
    }

    /** {@code layout} as it has to be for a texture of {@code actual} as its attachment number {@code index}. */
    public static synchronized RenderPassLayout fitting(RenderPassLayout layout, int index, GpuFormat actual) {
        if (actual != GpuFormat.RGBA16_FLOAT || index >= layout.attachmentFormats().size()
            || layout.attachmentFormats().get(index) != GpuFormat.RGBA8_UNORM) {
            return layout;
        }
        return CHANGED.computeIfAbsent(new Changed(layout, index), FloatLayouts::change);
    }

    private static RenderPassLayout change(Changed change) {
        RenderPassLayout layout = change.layout();
        RenderPassLayout.Builder builder = RenderPassLayout.builder(layout.name());
        List<RenderPassLayout.Builder.Attachment> attachments = new ArrayList<>();
        for (int index = 0; index < layout.attachmentFormats().size(); index++) {
            attachments.add(builder.withAttachment(index == change.attachment() ? GpuFormat.RGBA16_FLOAT : layout.attachmentFormats().get(index)));
        }
        for (RenderPassLayout.Subpass subpass : layout.subpasses()) {
            RenderPassLayout.Builder.Subpass copy = builder.withSubpass(subpass.name());
            for (int index : subpass.inputAttachments()) {
                copy.withInputAttachment(index < 0 ? null : attachments.get(index));
            }
            for (int index : subpass.colorAttachments()) {
                copy.withColorAttachment(index < 0 ? null : attachments.get(index));
            }
            if (subpass.depthStencilAttachment() >= 0) {
                copy.withDepthAttachment(attachments.get(subpass.depthStencilAttachment()));
            }
        }
        return builder.build();
    }
}
