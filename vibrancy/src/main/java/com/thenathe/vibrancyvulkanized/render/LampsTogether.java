package com.thenathe.vibrancyvulkanized.render;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLight;
import com.thenathe.vibrancyvulkanized.rt.LampTable;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import com.thenathe.vibrancyvulkanized.rt.RayTracingSupport;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.client.Minecraft;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.RaytracedLight;
import net.typho.vibrancy.util.ShadowMap;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Lights terrain and entities with all lamps that have shadow maps in one go, where otherwise everything that a lamp reaches
 * is drawn again for each of them. The shader looks up which lamps reach a place in a {@link LampGrid}, so what is drawn
 * comes once, however many lamps there are.
 *
 * <p>The picture is the same as with one lamp after the other. What needs them in an order or on their own is still drawn
 * that way: lights that move, the relief of textures and what is ray traced of a lamp.
 *
 * <p>It is also where the shadows of lamps take their part of the game's own light ({@code lamp_shade.glsl}). How much that is
 * depends on all lamps at a place, so it can't be done for one after the other. It costs nothing extra where the lamps are
 * drawn together. Otherwise it is a pass of its own before any lamp, always with shadow maps, as rays would have to be sent twice.
 */
final class LampsTogether {
    /** With fewer lamps than this, drawing them by themselves is no more work. */
    private static final int FEWEST = 4;
    /** See {@code lamp_grid.glsl}. */
    private static final int LAMP_BYTES = 48;
    private static final int SECTION_MASK_INTS = RenderRegion.REGION_SIZE / Integer.SIZE;

    private static final BindGroupLayout BIND_GROUP_LAYOUT = createLayout();
    private static final BindGroupLayout TRACED_LAYOUT = startLayout()
            .withUniform("u_TransmissionTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /** What the device can bind for one shader, unsigned. Set by hand only to try out the way without. */
    private static final Supplier<Integer> MOST_TEXTURES = Suppliers.memoize(() -> Integer.getInteger("vibrancy.debug.maxTextures", RayTracingSupport.maxSamplersPerStage()));

    private final ShadowMapProvider shadowMaps;
    private final LampGrid grid = new LampGrid();

    /** The lamps in the grid, by the number they have in there. All that have a map are, so that turning around doesn't change it. */
    private final Map<RaytracedLight, Integer> numbers = new IdentityHashMap<>();
    private int gridVersion = -1;

    /** Those that are drawn in this frame. */
    private final List<RaytracedLight> drawn = new ArrayList<>();
    /** The sections they reach, a bit for each. */
    private final Map<RenderRegion, int[]> litSections = new IdentityHashMap<>();
    private boolean isActive;

    /** Those whose shadows are in the game's light as well, which are all that have a map. */
    private final List<RaytracedLight> shading = new ArrayList<>();
    private boolean isShading;
    /** Whether one draw does both on terrain. */
    private boolean isShadeWithLight;
    /** Where rays find the lamps, null while their shadows are on maps. */
    private @Nullable LampTable traced;

    /** The driver doesn't take the shaders. */
    private static boolean isBroken;
    private static boolean isShadeBroken;

    private @Nullable GpuBuffer lamps;
    private @Nullable GpuBuffer cells;
    private @Nullable GpuBuffer lists;
    private ByteBuffer staging = MemoryUtil.memAlloc(1 << 14);

    LampsTogether(ShadowMapProvider shadowMaps) {
        this.shadowMaps = shadowMaps;
    }

    private static BindGroupLayout.Builder startLayout() {
        return BindGroupLayout.builder()
                .withUniform("u_Lamps", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
                .withUniform("u_LampCells", UniformType.TEXEL_BUFFER, GpuFormat.RG32_UINT)
                .withUniform("u_LampLists", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT);
    }

    private static BindGroupLayout createLayout() {
        BindGroupLayout.Builder builder = startLayout();

        for (int page = 0; page < ShadowMapSlots.PAGES; page++) {
            builder.withUniform("u_ShadowPage" + page, UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("u_TintDepthPage" + page, UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("u_TintColorPage" + page, UniformType.COMBINED_IMAGE_SAMPLER);
        }

        return builder.build();
    }

    static BindGroupLayout getBindGroupLayout() {
        return BIND_GROUP_LAYOUT;
    }

    /** For {@link #prepareShadeFromRays}. */
    static BindGroupLayout getTracedLayout() {
        return TRACED_LAYOUT;
    }

    /**
     * Outside of render passes, once the maps for this frame are drawn. {@code share} is how much of a light is drawn with its
     * shadow map.
     */
    void prepare(List<RaytracedLight> visible, ToDoubleFunction<RaytracedLight> share, LightFrame frame) {
        startFrame();
        boolean canDraw = VibrancySettings.lampsTogether && !isBroken
                && isWithinLimits(LightPipelines.lampsTogether(null, false, false, false))
                && isWithinLimits(LightPipelines.lampsTogether(null, true, false, false));
        boolean canShade = wantsShade() && !isShadeBroken && isWithinLimits(LightPipelines.lampShade(null, false));

        if (!canDraw && !canShade) {
            return;
        }

        boolean isAnyTraced = false;

        for (RaytracedLight light : visible) {
            if (light instanceof DynamicLight || !shadowMaps.isReady(light)) {
                continue;
            }

            double ofMap = share.applyAsDouble(light);
            shading.add(light);
            isAnyTraced |= ofMap < 1.0;

            if (ofMap > 0.0) {
                drawn.add(light);
            }
        }

        boolean canDrawBoth = canDraw && canShade && !isAnyTraced && !SurfaceShading.hasRelief(false);

        if (shading.isEmpty() || !canShade && drawn.size() < FEWEST || !updateGrid()) {
            return;
        }

        writeLamps(share, frame);
        shading.forEach(this::addLitSections);
        isActive = canDraw && (canDrawBoth || drawn.size() >= FEWEST);
        isShading = canShade;
        isShadeWithLight = canDrawBoth;
    }

    /**
     * The same where there are no shadow maps. Only takes the shadows of lamps out of the game's own light then, as all lamps are
     * drawn by themselves. {@code isTraced} tells which of them rays are ready for.
     */
    void prepareShadeFromRays(List<RaytracedLight> visible, Predicate<RaytracedLight> isTraced, LightFrame frame) {
        startFrame();
        LampTable table = RayTracing.lampTable();

        if (table == null || !wantsShade() || isShadeBroken || !isWithinLimits(LightPipelines.lampShade(null, true))) {
            return;
        }

        for (RaytracedLight light : visible) {
            if (!(light instanceof DynamicLight) && isTraced.test(light) && table.numbers().containsKey(light)) {
                shading.add(light);
            }
        }

        if (shading.isEmpty() || !updateGrid(table.numbers().keySet())) {
            return;
        }

        traced = table;
        writeLamps(light -> 1.0, frame);
        shading.forEach(this::addLitSections);
        isShading = true;
    }

    private void startFrame() {
        drawn.clear();
        shading.clear();
        litSections.clear();
        isActive = false;
        isShading = false;
        isShadeWithLight = false;
        traced = null;
    }

    /** Whether shadows of lamps are drawn in the game's own light. Every lamp needs a shadow map then, ray traced or not. */
    static boolean wantsShade() {
        return VibrancySettings.shadowDarkness > 0.0F;
    }

    /**
     * Vulkan only promises 16 textures in a shader, which the maps alone are more than. A driver doesn't have to refuse a
     * shader with too many, so it can't be left to that.
     */
    private static boolean isWithinLimits(RenderPipeline pipeline) {
        int textures = 0;

        for (BindGroupLayout layout : pipeline.getBindGroupLayouts()) {
            for (var uniform : layout.uniforms()) {
                // buffers that are read by texel count as well
                if (uniform.type() == UniformType.COMBINED_IMAGE_SAMPLER || uniform.type() == UniformType.TEXEL_BUFFER) {
                    textures++;
                }
            }
        }

        return Integer.compareUnsigned(textures, MOST_TEXTURES.get()) <= 0;
    }

    /** Returns false if the device can't have buffers that large. */
    private boolean updateGrid() {
        if (gridVersion != shadowMaps.getSolidChanges()) {
            List<RaytracedLight> ready = new ArrayList<>();
            shadowMaps.forEachReady(ready::add);
            buildGrid(ready);
            gridVersion = shadowMaps.getSolidChanges();
        }

        return fits();
    }

    /** The same for lamps without maps. */
    private boolean updateGrid(Set<RaytracedLight> lights) {
        List<RaytracedLight> still = lights.stream().filter(light -> !(light instanceof DynamicLight)).toList();

        if (gridVersion != -1 || numbers.size() != still.size() || !numbers.keySet().containsAll(still)) {
            buildGrid(still);
            // the next one from maps has to be made again
            gridVersion = -1;
        }

        return fits();
    }

    private void buildGrid(List<RaytracedLight> lights) {
        List<int[]> cellsOfLamps = new ArrayList<>();
        numbers.clear();

        for (RaytracedLight light : lights) {
            if (!(light instanceof DynamicLight)) {
                numbers.put(light, numbers.size());
                cellsOfLamps.add(light.getLampCells());
            }
        }

        grid.build(cellsOfLamps);

        if (fits()) {
            cells = write(cells, "Lamp cells", grid.getTable(), grid.getTable().length);
            lists = write(lists, "Lamp lists", grid.getLists(), grid.getListsLength());
        }
    }

    private boolean fits() {
        int most = RenderSystem.getDevice().getDeviceInfo().limits().maxTexelBufferElements();
        return grid.getTable().length / 2 <= most && grid.getListsLength() <= most;
    }

    private void writeLamps(ToDoubleFunction<RaytracedLight> share, LightFrame frame) {
        int size = numbers.size() * LAMP_BYTES;
        ByteBuffer data = staging(size);
        MemoryUtil.memSet(data, 0);

        for (RaytracedLight light : shading) {
            Vector3f color = light.color(frame, 1.0F);
            EntityShadowMaps.Row entityShadows = light.getEntityShadows();
            int flags = traced != null ? BlockLightRenderer.rayFlagsOf(light) : shadowMaps.flagsOf(light) | (entityShadows == null ? 0 : entityShadows.flags());

            data.position(numbers.get(light) * LAMP_BYTES);
            data.putFloat((float) (light.x - frame.camera.intX)).putFloat((float) (light.y - frame.camera.intY)).putFloat((float) (light.z - frame.camera.intZ));
            data.putFloat(light.info.radius());
            data.putFloat(color.x).putFloat(color.y).putFloat(color.z).putInt(flags);
            data.putInt(traced != null ? traced.numbers().get(light) : light.shadowPlaces());
            data.putFloat(light.state.getLightEmission()).putFloat(light.getLimitFade()).putFloat((float) share.applyAsDouble(light));
        }

        lamps = write(lamps, "Lamps", data.rewind());
    }

    private void addLitSections(RaytracedLight light) {
        light.getSections().forEach((region, sections) -> {
            int[] mask = litSections.computeIfAbsent(region, unknown -> new int[SECTION_MASK_INTS]);

            for (RenderSection section : sections) {
                mask[section.getSectionIndex() / Integer.SIZE] |= 1 << section.getSectionIndex() % Integer.SIZE;
            }
        });
    }

    private ByteBuffer staging(int size) {
        if (staging.capacity() < size) {
            MemoryUtil.memFree(staging);
            staging = MemoryUtil.memAlloc(size + size / 2);
        }

        return staging.clear().limit(size);
    }

    private GpuBuffer write(@Nullable GpuBuffer buffer, String name, int[] data, int length) {
        ByteBuffer bytes = staging(length * Integer.BYTES);
        bytes.asIntBuffer().put(data, 0, length);
        return write(buffer, name, bytes);
    }

    /** Returns {@code buffer} if it is large enough, or else a new one in its place. */
    private static GpuBuffer write(@Nullable GpuBuffer buffer, String name, ByteBuffer data) {
        GpuBuffer target = buffer;

        if (target == null || target.size() < data.remaining()) {
            if (target != null) {
                target.close();
            }

            // whole texels, however large those are
            int size = (data.remaining() + data.remaining() / 2) / LAMP_BYTES * LAMP_BYTES + LAMP_BYTES;
            target = RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, size);
        }

        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target.slice(0, data.remaining()), data);
        return target;
    }

    /** The lamps drawn by {@link #renderTerrain} and {@link #renderEntities} in this frame, if those can. */
    List<RaytracedLight> getDrawn() {
        return drawn;
    }

    /** Whether terrain is lit by all of them in this frame, unless the driver turns out not to be able to. */
    boolean canDrawTerrain(boolean translucent) {
        return isActive && !SurfaceShading.hasRelief(translucent);
    }

    /** Returns false if nothing was drawn, and the lamps have to be drawn by themselves. */
    boolean renderTerrain(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!canDrawTerrain(translucent)) {
            return false;
        }

        if (!drawTerrain(pass, frame, translucent, LightPipelines.lampsTogether(null, translucent, isEightBits(pass), isShadeWithLight && !translucent))) {
            isBroken = true;
            return false;
        }

        return true;
    }

    /** Takes from the game's light on terrain what the shadows of lamps do, before any light, unless {@link #renderTerrain} will. */
    void shadeTerrain(RenderPass pass, LightFrame frame) {
        if (isShading && !isShadeWithLight && !drawTerrain(pass, frame, false, LightPipelines.lampShade(null, traced != null))) {
            isShadeBroken = true;
        }
    }

    private boolean drawTerrain(RenderPass pass, LightFrame frame, boolean translucent, RenderPipeline pipeline) {
        if (!LightPipelines.use(pass, pipeline)) {
            return false;
        }

        BlockLightRenderer.bindTerrainTextures(pass);
        EntityShadowMaps.bind(pass);
        bind(pass);

        VisibleTerrain.draw(pass, pipeline, frame.camera, translucent, sections -> litSections.containsKey(sections.getRegion()), region -> {
            int[] mask = litSections.get(region);
            PushConstants constants = startConstants(
                    region.getOriginX() - frame.camera.intX,
                    region.getOriginY() - frame.camera.intY,
                    region.getOriginZ() - frame.camera.intZ,
                    frame.ageOf(region),
                    region.getId(),
                    frame)
                    .ints(mask[0], mask[1], mask[2], mask[3])
                    .ints(mask[4], mask[5], mask[6], mask[7]);
            withTracedLamps(constants).push(pass);
        });

        return true;
    }

    /** The same for entities. Their shadow maps and {@link EntityLayers} have to be bound. */
    boolean renderEntities(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!isActive) {
            return false;
        }

        boolean isEightBits = isEightBits(pass);
        Drawn result = drawEntities(pass, frame, drawn, translucent, false, format -> LightPipelines.lampsTogether(format, translucent, isEightBits, false));
        isBroken |= result != Drawn.ALL;
        return result != Drawn.NONE;
    }

    /** The same as {@link #shadeTerrain} for entities, where nothing else does it. */
    void shadeEntities(RenderPass pass, LightFrame frame) {
        if (isShading) {
            isShadeBroken |= drawEntities(pass, frame, shading, false, true, format -> LightPipelines.lampShade(format, traced != null)) != Drawn.ALL;
        }
    }

    private enum Drawn { ALL, SOME, NONE }

    private Drawn drawEntities(RenderPass pass, LightFrame frame, List<RaytracedLight> lights, boolean translucent, boolean onlyWithLightLevel,
                               Function<VertexFormat, RenderPipeline> pipelines) {
        boolean[] isLit = findLitEntries(lights, translucent);
        VertexFormat format = null;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() != translucent || onlyWithLightLevel && !batch.hasLightLevel()) {
                continue;
            }

            for (int part = 0; part < batch.size(); part++) {
                if (isLit[batch.entry(part).index]) {
                    batch.collect(part);
                }
            }

            if (QuadDraws.isEmpty()) {
                continue;
            }

            if (batch.key.format() != format) {
                boolean isFirst = format == null;
                format = batch.key.format();

                RenderPipeline pipeline = pipelines.apply(format);

                // one shader for all formats, so either none of them works or all do
                if (!isWithinLimits(pipeline) || !EntityGeometry.usePipeline(pass, pipeline)) {
                    QuadDraws.clear();
                    return isFirst ? Drawn.NONE : Drawn.SOME;
                }

                if (isFirst) {
                    bind(pass);
                }
            }

            PushConstants constants = startConstants(
                    (float) (frame.camera.x - frame.camera.intX),
                    (float) (frame.camera.y - frame.camera.intY),
                    (float) (frame.camera.z - frame.camera.intZ),
                    0.0F,
                    batch.getLayers(),
                    frame);
            withTracedLamps(constants).push(pass);
            batch.bindTexture(pass);
            batch.bindMaterial(pass);
            QuadDraws.draw(pass);
        }

        return Drawn.ALL;
    }

    private boolean[] findLitEntries(List<RaytracedLight> lights, boolean translucent) {
        List<EntityGeometry.Entry> entries = EntityGeometry.getEntries();
        boolean[] isLit = new boolean[entries.size()];

        for (EntityGeometry.Entry entry : entries) {
            if (entry.isVisible && entry.hasDraws(translucent)) {
                for (RaytracedLight light : lights) {
                    if (entry.isReachedBy(light)) {
                        isLit[entry.index] = true;
                        break;
                    }
                }
            }
        }

        return isLit;
    }

    private PushConstants startConstants(float x, float y, float z, float age, float regionOrLayers, LightFrame frame) {
        return PushConstants.begin()
                .vec4(x, y, z, 0.0F)
                .vec4(age, regionOrLayers, VibrancySettings.specularExponent, RaytracedLight.specularStrength())
                .ints(frame.camera.intX, frame.camera.intY, frame.camera.intZ, grid.getShift());
    }

    private PushConstants withTracedLamps(PushConstants constants) {
        return traced == null ? constants : constants.longs(traced.scene(), traced.lamps());
    }

    private void bind(RenderPass pass) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        pass.setUniform("u_Lamps", lamps);
        pass.setUniform("u_LampCells", cells);
        pass.setUniform("u_LampLists", lists);
        pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));

        if (traced != null) {
            pass.setUniform("u_TransmissionTex",
                    Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView(), sampler);
            // only asked by rays that go where a map leaves open what is lit
            pass.setUniform("u_ShadowTex", ShadowMap.getEmpty().getDepth(), sampler);
            pass.setUniform("u_TranslucentDepthTex", ShadowMap.getEmpty().getDepth(), sampler);
            return;
        }

        for (int page = 0; page < ShadowMapSlots.PAGES; page++) {
            ShadowMap tint = shadowMaps.getTranslucentPages().pageOrEmpty(page);
            pass.setUniform("u_ShadowPage" + page, shadowMaps.getSolidPages().pageOrEmpty(page).getDepth(), sampler);
            pass.setUniform("u_TintDepthPage" + page, tint.getDepth(), sampler);
            pass.setUniform("u_TintColorPage" + page, tint.getColor(), sampler);
        }
    }

    /** Whether every lamp would be rounded when it is added to the picture. */
    private static boolean isEightBits(RenderPass pass) {
        return pass.layout().attachmentFormats().getFirst() == GpuFormat.RGBA8_UNORM;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    static void retry() {
        isBroken = false;
        isShadeBroken = false;
    }

    /** Until the next {@link #prepare}. */
    void stop() {
        drawn.clear();
        shading.clear();
        litSections.clear();
        numbers.clear();
        gridVersion = -1;
        isActive = false;
        isShading = false;
        traced = null;
    }

    void close() {
        stop();

        for (GpuBuffer buffer : new GpuBuffer[] {lamps, cells, lists}) {
            if (buffer != null) {
                buffer.close();
            }
        }

        lamps = null;
        cells = null;
        lists = null;
    }
}
