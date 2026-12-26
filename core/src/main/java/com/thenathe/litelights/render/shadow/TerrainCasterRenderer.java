package com.thenathe.litelights.render.shadow;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.pipeline.PipelineOwners;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.List;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Draws section caster meshes into the sun shadow map. */
public final class TerrainCasterRenderer {
    public static final VertexFormat CASTER_FORMAT = VertexFormat.builder(0)
        .addAttribute("Position", GpuFormat.RGBA16_UINT)
        .addAttribute("UV0", GpuFormat.RG16_UNORM)
        .build();
    private static final int PUSH_CONSTANT_SIZE = 64;

    /**
     * Depth only, both faces (a one-block wall casts from either side), with a little slope-scaled
     * depth bias on top of the normal offset the receiving shaders apply. For many sections in one call:
     * the vertices say where in the tile their section is ({@link CasterGroups}).
     */
    public static final RenderPipeline TILE_PIPELINE = casters("terrain_shadow_casters_tile").withShaderDefine("TILE").build();
    /** A/B switch: side B draws all of a Realtime map in every frame, and not only what can cast a shadow into the picture. */
    public static final String DRAW_ALL = "shadows.every_frame_whole";

    static {
        PipelineOwners.claim(RenderFeature.SHADOWS, TILE_PIPELINE);
    }

    /** First index, number of indices and first vertex, as the graphics driver takes them. */
    private static final int INTS_PER_DRAW = 3;

    private final Matrix4f sectionMatrix = new Matrix4f();
    /** The sections of one group that are drawn. Kept for the next frame, and grows with the largest group. */
    private IntBuffer groupDraws = MemoryUtil.memAllocInt(512 * INTS_PER_DRAW);

    private static RenderPipeline.Builder casters(String name) {
        return RenderPipeline.builder()
            .withLocation(LiteLightsClient.id("pipeline/" + name))
            .withVertexShader(LiteLightsClient.id("shadow/terrain_caster"))
            .withFragmentShader(LiteLightsClient.id("shadow/terrain_caster"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, CASTER_FORMAT)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true, 1.5f, 1.0f))
            .withCull(false)
            .withPushConstantSize(PUSH_CONSTANT_SIZE);
    }

    /**
     * Draws one frame's share of a redraw into the map's back texture, clearing it first on the
     * redraw's first frame. Sections that follow each other in the share and are in the same buffer and
     * the same tile go to the graphics driver in one call, as in {@link #drawFrame}:
     * {@link SunShadowMap#beginRedraw} puts them in that order.
     */
    public void draw(SunShadowMap map, LongArrayList sections, ShadowCasterStore store, GpuTextureView blockAtlas, boolean clear) {
        RedrawTimings.begin();
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipeline(TILE_PIPELINE, PassLayouts.only(PassLayouts.of(map.drawTarget())));
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(Math.max(6, store.groups().largestQuadCount() * 6));
        RenderPassDescriptor.Builder targets = PassLayouts.descriptor(() -> "LiteLights sun shadow", map.drawTarget());
        if (clear) {
            targets.withAttachment(map.drawTarget(), 1.0f);
        } else {
            targets.withAttachment(map.drawTarget());
        }
        RenderPassDescriptor descriptor = targets.build();
        int mostPerCall = mostDrawsPerCall();
        LightSpace space = map.drawingSpace();
        Vector3d anchor = space.anchor();
        if (groupDraws.capacity() < sections.size() * INTS_PER_DRAW) {
            groupDraws = MemoryUtil.memRealloc(groupDraws, sections.size() * 2 * INTS_PER_DRAW);
        }
        int drawn = 0;
        int calls = 0;
        long quads = 0;
        try (RenderPass pass = GuardedRenderPass.open(descriptor);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(pipeline);
            pass.setUniform("Sampler0", blockAtlas, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            ByteBuffer push = stack.malloc(PUSH_CONSTANT_SIZE);
            GpuBuffer boundPage = null;
            int next = 0;
            while (next < sections.size()) {
                long first = sections.getLong(next);
                ShadowCasterStore.SectionCasters casters = store.get(first);
                if (casters == null) {
                    // left the store since the redraw began
                    next++;
                    continue;
                }
                GpuBuffer page = casters.buffer();
                groupDraws.clear();
                while (casters != null && casters.buffer() == page && CasterGroups.inSameTile(first, casters.sectionKey())) {
                    groupDraws.put(0).put(casters.quadCount() * 6).put(casters.firstVertex());
                    quads += casters.quadCount();
                    next++;
                    casters = next < sections.size() ? store.get(sections.getLong(next)) : null;
                }
                groupDraws.flip();
                int draws = groupDraws.remaining() / INTS_PER_DRAW;
                pushTransform(pass, push, space, CasterGroups.tileOriginX(first) - anchor.x, CasterGroups.tileOriginY(first) - anchor.y,
                    CasterGroups.tileOriginZ(first) - anchor.z);
                // Sections share a few large buffers; bind one only when it changes.
                if (page != boundPage) {
                    boundPage = page;
                    pass.setVertexBuffer(0, boundPage.slice());
                }
                calls += drawCollected(pass, draws, mostPerCall);
                drawn += draws;
            }
        }
        RedrawTimings.end(drawn, calls, quads);
    }

    /**
     * Draws a map that is drawn in every frame ({@link SunShadowMap#placeForFrame}), all at once. Returns how many
     * sections there were to draw.
     */
    public int drawFrame(SunShadowMap map, ShadowCasterStore store, GpuTextureView blockAtlas) {
        RedrawTimings.begin();
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipeline(TILE_PIPELINE, PassLayouts.only(PassLayouts.of(map.drawTarget())));
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(Math.max(6, store.groups().largestQuadCount() * 6));
        RenderPassDescriptor.Builder targets = PassLayouts.descriptor(() -> "LiteLights sun shadow", map.drawTarget());
        targets.withAttachment(map.drawTarget(), 1.0f);
        RenderPassDescriptor descriptor = targets.build();
        int mostPerCall = mostDrawsPerCall();
        LightSpace space = map.drawingSpace();
        Vector3d anchor = space.anchor();
        int sections = 0;
        int calls = 0;
        long quads = 0;
        try (RenderPass pass = GuardedRenderPass.open(descriptor);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(pipeline);
            pass.setUniform("Sampler0", blockAtlas, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            ByteBuffer push = stack.malloc(PUSH_CONSTANT_SIZE);
            GpuBuffer boundPage = null;
            for (CasterGroups.Group group : store.groups().all()) {
                long groupQuads = collect(group, map);
                int draws = groupDraws.remaining() / INTS_PER_DRAW;
                if (draws == 0) {
                    continue;
                }
                pushTransform(pass, push, space, group.originX() - anchor.x, group.originY() - anchor.y, group.originZ() - anchor.z);
                if (group.buffer != boundPage) {
                    boundPage = group.buffer;
                    pass.setVertexBuffer(0, boundPage.slice());
                }
                calls += drawCollected(pass, draws, mostPerCall);
                sections += draws;
                quads += groupQuads;
            }
        }
        RedrawTimings.end(sections, calls, quads);
        return sections;
    }

    /** Puts the sections of a group that belong in the map into {@link #groupDraws}, and returns how many quads they have. */
    private long collect(CasterGroups.Group group, SunShadowMap map) {
        List<ShadowCasterStore.SectionCasters> sections = group.sections;
        if (groupDraws.capacity() < sections.size() * INTS_PER_DRAW) {
            groupDraws = MemoryUtil.memRealloc(groupDraws, sections.size() * 2 * INTS_PER_DRAW);
        }
        groupDraws.clear();
        long quads = 0;
        for (int i = 0; i < sections.size(); i++) {
            ShadowCasterStore.SectionCasters casters = sections.get(i);
            long key = casters.sectionKey();
            if (map.holds(SectionPos.sectionToBlockCoord(SectionPos.x(key)) + 8.0,
                SectionPos.sectionToBlockCoord(SectionPos.y(key)) + 8.0,
                SectionPos.sectionToBlockCoord(SectionPos.z(key)) + 8.0)) {
                groupDraws.put(0).put(casters.quadCount() * 6).put(casters.firstVertex());
                quads += casters.quadCount();
            }
        }
        groupDraws.flip();
        return quads;
    }

    /** How many sections the graphics driver takes in one call. */
    private static int mostDrawsPerCall() {
        DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
        return device.features().multiDrawDirectInterleaved() ? device.limits().maxMultiDrawDirectInterleavedDrawCount() : 1;
    }

    /** Returns in how many calls. */
    private int drawCollected(RenderPass pass, int draws, int mostPerCall) {
        if (mostPerCall <= 1) {
            for (int i = 0; i < draws; i++) {
                pass.drawIndexed(groupDraws.get(i * INTS_PER_DRAW + 1), 1, 0, groupDraws.get(i * INTS_PER_DRAW + 2), 0);
            }
            return draws;
        }
        int calls = 0;
        for (int start = 0; start < draws; start += mostPerCall) {
            int count = Math.min(mostPerCall, draws - start);
            pass.multiDrawIndexed(groupDraws.slice(start * INTS_PER_DRAW, count * INTS_PER_DRAW), 1, 0, count);
            calls++;
        }
        return calls;
    }

    /** For packed positions whose section or tile starts at this place, relative to the middle of the map. */
    private void pushTransform(RenderPass pass, ByteBuffer push, LightSpace space, double originX, double originY, double originZ) {
        float offset = CasterMesh.POSITION_OFFSET;
        sectionMatrix.set(space.viewProjection())
            .translate((float) originX - offset, (float) originY - offset, (float) originZ - offset)
            .scale(1.0f / CasterMesh.POSITION_SCALE);
        sectionMatrix.get(0, push);
        pass.pushConstants(push);
    }
}
