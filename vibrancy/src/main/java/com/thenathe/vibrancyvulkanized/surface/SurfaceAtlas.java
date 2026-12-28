package com.thenathe.vibrancyvulkanized.surface;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.compat.Offenders;
import it.unimi.dsi.fastutil.ints.Int2FloatFunction;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.mixin.atlas.SpriteContentsAccessor;
import net.typho.vibrancy.mixin.atlas.TextureAtlasSpriteAccessor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/** Textures with the layout of the block atlas that hold the {@link SurfaceTexels} of every sprite. */
final class SurfaceAtlas implements AutoCloseable {
    /** All sides of a block, and null for quads that aren't at any of them. */
    private static final Direction[] SIDES = Arrays.copyOf(Direction.values(), Direction.values().length + 1);

    private static final int VARIANTS_TRIED = 16;

    private final GpuTexture texture;
    private final GpuTextureView view;
    /** Null without depth. */
    private final @Nullable GpuTexture depthTexture;
    private final @Nullable GpuTextureView depthView;
    /** Whether a texture with holes has relief, which only comes from a resource pack ({@link SurfaceHeights} gives it none). */
    private final boolean hasReliefInHoles;

    /** Of the whole atlas, {@code depth} is null if there is to be none. */
    private record Texels(byte[] surfaces, byte @Nullable [] depth, boolean hasReliefInHoles) {
    }

    /** {@code softness} is how much slopes come from the shapes a texture shows, see {@link SurfaceTexels.Model}. */
    SurfaceAtlas(TextureAtlas atlas, float softness, boolean withDepth) {
        GpuTexture blockTexture = atlas.getTexture().texture();
        int width = blockTexture.getWidth(0);
        int height = blockTexture.getHeight(0);
        int levels = blockTexture.getMipLevels();
        Texels drawn = draw(atlas, width, height, softness, withDepth);
        byte[] texels = drawn.surfaces;
        hasReliefInHoles = drawn.hasReliefInHoles;

        texture = createTexture("Block surfaces", GpuFormat.RGBA8_UNORM, width, height, levels);

        if (drawn.depth == null) {
            depthTexture = null;
            depthView = null;
        } else {
            depthTexture = createTexture("Block depths", GpuFormat.RGBA16_UINT, width, height, 1);
            depthView = RenderSystem.getDevice().createTextureView(depthTexture);
            fill(depthTexture, drawn.depth);
        }

        for (int level = 0; level < levels; level++) {
            upload(texture, texels, level, width, height);

            if (level < levels - 1) {
                texels = SurfaceTexels.halve(width, height, texels);
                width = Math.max(width / 2, 1);
                height = Math.max(height / 2, 1);
            }
        }

        view = RenderSystem.getDevice().createTextureView(texture);
    }

    private static GpuTexture createTexture(String name, GpuFormat format, int width, int height, int levels) {
        return RenderSystem.getDevice().createTexture(
                name,
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                format,
                width,
                height,
                1,
                levels
        );
    }

    @Nullable GpuTextureView depthView() {
        return depthView;
    }

    boolean hasReliefInHoles() {
        return hasReliefInHoles;
    }

    GpuTextureView view() {
        return view;
    }

    private static void upload(GpuTexture texture, byte[] texels, int level, int width, int height) {
        ByteBuffer data = MemoryUtil.memAlloc(texels.length);

        try {
            data.put(texels).flip();
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, level, 0, 0, 0, width, height);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** For texels of more than four bytes, which have to start at a multiple of their size. The game's own upload doesn't see to that. */
    private static void fill(GpuTexture texture, byte[] texels) {
        ByteBuffer data = MemoryUtil.memAlloc(texels.length);

        try {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuBufferSlice staged = encoder.transientMemory().uploadStaging(data.put(texels).flip(), texture.getFormat().blockSize(), GpuBuffer.USAGE_COPY_SRC);
            int width = texture.getWidth(0);
            int height = texture.getHeight(0);
            encoder.copyBufferToTexture(staged, 0, 0, width, height, texture, 0, 0, width, height, 0, 0);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static Texels draw(TextureAtlas atlas, int atlasWidth, int atlasHeight, float softness, boolean withDepth) {
        var texels = new byte[atlasWidth * atlasHeight * 4];
        Arrays.fill(texels, (byte) SurfaceTexels.MIDDLE);
        var depth = withDepth ? new byte[atlasWidth * atlasHeight * SurfaceTexels.DEPTH_BYTES] : null;
        Map<Identifier, Integer> edges = new HashMap<>();
        Map<Identifier, Usage> usages = findUsages(edges);
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        var hasReliefInHoles = new AtomicBoolean();
        TextureAtlas shineAtlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(Vibrancy.materialAtlasId);

        // finding the shapes in a texture takes a while, and no two sprites share a texel
        atlas.texturesByName.entrySet().parallelStream().forEach(entry -> {
            Identifier name = entry.getKey();
            TextureAtlasSprite sprite = entry.getValue();
            SpriteContents contents = sprite.contents();
            int width = contents.width();
            int height = contents.height();
            float[] brightness = average(contents, width, height, SurfaceAtlas::brightness);
            float[] shine = average(shineAtlas.getSprite(name).contents(), width, height, color -> ARGB.red(color) / 255.0F);
            Usage usage = usages.getOrDefault(name, Usage.UNKNOWN);
            SurfaceMaterial material = usage.material;
            boolean withRelief = withDepth || softness > 0.0F;
            SurfaceMaps maps = SurfaceMaps.read(resources, name, width, height, withRelief);
            float[] heights = withRelief ? givenHeights(width, height, usage, maps, resources) : null;

            if (heights != null) {
                material = material.withGivenHeights();

                if (withDepth && hasHoles(contents, width, height)) {
                    hasReliefInHoles.set(true);
                }
            } else if (withRelief) {
                heights = SurfaceHeights.of(width, height, colors(contents, width, height), material);
            }

            byte[] surface = SurfaceTexels.create(width, height, brightness, shine, material,
                    new SurfaceTexels.Model(heights, maps.slopes(), maps.roughness(), softness));
            byte[] columns = withDepth ? SurfaceTexels.createDepth(width, height, heights, brightness, material) : null;
            int bits = edges.getOrDefault(name, 0);
            // the space around a sprite repeats its edge, so that smaller mip levels don't mix it with anything else
            int padding = ((TextureAtlasSpriteAccessor) sprite).vibrancy$padding();

            for (int y = 0; y < height + 2 * padding; y++) {
                for (int x = 0; x < width + 2 * padding; x++) {
                    int from = Math.clamp(y - padding, 0, height - 1) * width + Math.clamp(x - padding, 0, width - 1);
                    int to = (sprite.getY() + y) * atlasWidth + sprite.getX() + x;
                    System.arraycopy(surface, from * 4, texels, to * 4, 4);

                    if (columns != null) {
                        System.arraycopy(columns, from * SurfaceTexels.DEPTH_BYTES, depth, to * SurfaceTexels.DEPTH_BYTES, SurfaceTexels.DEPTH_BYTES);
                        depth[(to + 1) * SurfaceTexels.DEPTH_BYTES - 1] |= (byte) bits;
                    }
                }
            }
        });

        return new Texels(texels, depth, hasReliefInHoles.get());
    }

    /** What a resource pack says, null if it says nothing. */
    private static float @Nullable [] givenHeights(int width, int height, Usage usage, SurfaceMaps maps, ResourceManager resources) {
        float[] given = usage.heights == null ? null : SurfaceMaps.readHeights(resources, usage.heights, width, height);
        return given == null ? maps.heights() : given;
    }

    private static boolean hasHoles(SpriteContents contents, int width, int height) {
        for (float opacity : average(contents, width, height, color -> ARGB.alpha(color) / 255.0F)) {
            if (opacity < 1.0F) {
                return true;
            }
        }

        return false;
    }

    /** Red, green and blue of each texel, NaN where there is a hole. */
    private static float[] colors(SpriteContents contents, int width, int height) {
        var colors = new float[width * height * 3];
        // what can be seen through has no depth: plants, windows and water
        float[] red = average(contents, width, height, color -> ARGB.alpha(color) < 250 ? Float.NaN : ARGB.red(color) / 255.0F);
        float[] green = average(contents, width, height, color -> ARGB.green(color) / 255.0F);
        float[] blue = average(contents, width, height, color -> ARGB.blue(color) / 255.0F);

        for (int i = 0; i < red.length; i++) {
            colors[i * 3] = red[i];
            colors[i * 3 + 1] = green[i];
            colors[i * 3 + 2] = blue[i];
        }

        return colors;
    }

    private static float brightness(int color) {
        if (ARGB.alpha(color) < 26) {
            return Float.NaN;
        }

        return (ARGB.red(color) * 0.3F + ARGB.green(color) * 0.59F + ARGB.blue(color) * 0.11F) / 255.0F;
    }

    /** Over all frames of an animation, which leaves only what stays in place. Null if the size is another one. */
    private static float[] average(SpriteContents contents, int width, int height, Int2FloatFunction value) {
        if (contents.width() != width || contents.height() != height) {
            return null;
        }

        NativeImage image = ((SpriteContentsAccessor) contents).vibrancy$originalImage();
        int columns = image.getWidth() / width;
        int frames = columns * (image.getHeight() / height);
        var averages = new float[width * height];

        for (int index = 0; index < averages.length; index++) {
            float sum = 0.0F;

            for (int frame = 0; frame < frames; frame++) {
                sum += value.get(image.getPixel(frame % columns * width + index % width, frame / columns * height + index / width));
            }

            averages[index] = sum / frames;
        }

        return averages;
    }

    /** What the block that uses a sprite is made of, and the image a resource pack has for its heights, if any. */
    private record Usage(SurfaceMaterial material, @Nullable Identifier heights) {
        static final Usage UNKNOWN = new Usage(SurfaceMaterial.FALLBACK, null);
    }

    /**
     * Looks up which blocks use a sprite. Where that is more than one, the block it is named after counts, or else the first.
     * Also finds the {@link SpriteEdges} of each.
     */
    private static Map<Identifier, Usage> findUsages(Map<Identifier, Integer> edges) {
        var models = Minecraft.getInstance().getModelManager();
        var usages = new HashMap<Identifier, Usage>();
        Set<BlockStateModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var parts = new ArrayList<BlockStateModelPart>();
        RandomSource random = RandomSource.create(0);
        var offenders = new Offenders<Identifier>("its textures get a common surface", block -> "The model of the block " + block);

        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            Usage usage = usageOf(block);

            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BlockStateModel model = models.getBlockStateModelSet().get(state);

                if (!seen.add(model)) {
                    continue;
                }

                // models of mods can expect to be asked only while a chunk is meshed
                offenders.guard(id, () -> {
                    use(usages, model.particleMaterial().sprite(), id, usage);
                    parts.clear();
                    model.collectParts(random, parts);

                    for (BlockStateModelPart part : parts) {
                        for (Direction side : SIDES) {
                            for (var quad : part.getQuads(side)) {
                                use(usages, quad.materialInfo().sprite(), id, usage);
                            }
                        }
                    }

                    if (state.isSolidRender()) {
                        SpriteEdges.add(edges, variantsOf(model));
                    }
                });
            }
        }

        useFluid(usages, Fluids.WATER, Blocks.WATER);
        useFluid(usages, Fluids.LAVA, Blocks.LAVA);
        return usages;
    }

    /** The sides of a block in its random variants, as many as are likely to be among a few tries. */
    private static List<SpriteEdges.Side[]> variantsOf(BlockStateModel model) {
        var variants = new ArrayList<SpriteEdges.Side[]>();
        var parts = new ArrayList<BlockStateModelPart>();

        for (int seed = 0; seed < VARIANTS_TRIED; seed++) {
            parts.clear();
            model.collectParts(RandomSource.create(seed * 7919L), parts);
            SpriteEdges.Side[] sides = SpriteEdges.sidesOf(parts);

            if (variants.stream().noneMatch(known -> Arrays.equals(known, sides))) {
                variants.add(sides);
            }
        }

        return variants;
    }

    @SuppressWarnings("deprecation")
    private static void use(Map<Identifier, Usage> usages, TextureAtlasSprite sprite, Identifier block, Usage usage) {
        Identifier name = sprite.contents().name();

        if (!sprite.atlasLocation().equals(TextureAtlas.LOCATION_BLOCKS)) {
            return;
        }

        if (name.equals(block.withPrefix("block/"))) {
            usages.put(name, usage);
        } else {
            usages.putIfAbsent(name, usage);
        }
    }

    private static void useFluid(Map<Identifier, Usage> usages, Fluid fluid, Block block) {
        var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());

        for (Material.Baked sprite : new Material.Baked[] {model.stillMaterial(), model.flowingMaterial(), model.overlayMaterial()}) {
            if (sprite != null) {
                usages.put(sprite.sprite().contents().name(), usageOf(block));
            }
        }
    }

    private static Usage usageOf(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        SurfaceMaterial usual = SurfaceMaterial.of(block);
        SurfaceMaterial material = usual.adjusted(VibrancySettings.reliefOfKind.get(usual.kind()), VibrancySettings.roughnessOfKind.get(usual.kind()));
        SurfaceFiles.Change change = SurfaceFiles.changes().get(id);

        return change == null ? new Usage(material, null) : new Usage(change.apply(material), change.heights());
    }

    @Override
    public void close() {
        if (depthTexture != null) {
            depthView.close();
            depthTexture.close();
        }

        view.close();
        texture.close();
    }
}
