package com.thenathe.lightwork.lighting.surface;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.SurfaceKind;
import com.thenathe.lightwork.lighting.compat.Offenders;
import com.thenathe.lightwork.lighting.mixin.atlas.SpriteContentsAccessor;
import com.thenathe.lightwork.lighting.mixin.atlas.TextureAtlasSpriteAccessor;
import it.unimi.dsi.fastutil.ints.Int2FloatFunction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * Works out the {@link SurfaceTexels} of every sprite of the block atlas, which takes a second or more with large textures and
 * so happens on threads of its own. All that it reads of the game is taken on the render thread first and stays as it is,
 * except for the images of the sprites: {@link #cancel} has to come before those are closed.
 */
final class SurfaceDrawing {
    /** All sides of a block, and null for quads that aren't at any of them. */
    private static final Direction[] SIDES = Arrays.copyOf(Direction.values(), Direction.values().length + 1);

    private static final int VARIANTS_TRIED = 16;

    /** Shared by all drawings, of which there is only ever one. Its threads end by themselves when there is nothing to do. */
    private static final ForkJoinPool WORKERS = new ForkJoinPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 8), pool -> {
        ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
        thread.setName("Lightwork lighting surfaces");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    }, null, false);

    /** What the resource packs give. */
    record Source(
            GpuTextureView texture,
            Map<Identifier, TextureAtlasSprite> sprites,
            TextureAtlas shine,
            BlockStateModelSet models,
            FluidStateModelSet fluids,
            Map<Identifier, SurfaceFiles.Change> changes
    ) {
        static Source current() {
            Minecraft minecraft = Minecraft.getInstance();
            TextureAtlas blocks = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);

            return new Source(
                    blocks.getTexture().textureView(),
                    blocks.texturesByName,
                    minecraft.getAtlasManager().getAtlasOrThrow(Lighting.materialAtlasId),
                    minecraft.getModelManager().getBlockStateModelSet(),
                    minecraft.getModelManager().getFluidStateModelSet(),
                    SurfaceFiles.changes()
            );
        }

        /** They are all replaced when the packs are loaded again. */
        boolean isSame(Source other) {
            return texture == other.texture && models == other.models && changes == other.changes;
        }
    }

    /** What the settings give. {@code softness} is how much slopes come from the shapes a texture shows, see {@link SurfaceTexels.Model}. */
    record Look(float softness, Map<SurfaceKind, Float> relief, Map<SurfaceKind, Float> roughness, boolean withDepth) {
    }

    /**
     * What the world gives, whose data packs say what blocks are made of. With the same source and look, the same blocks make
     * the same surfaces.
     */
    record KnownBlocks(Map<Identifier, Usage> usages, Map<Identifier, Integer> edges) {
    }

    /**
     * Of the whole atlas, with {@code levels} the surfaces in all their mip levels. {@code depth} is null if there is to be none.
     * {@code hasReliefInHoles} is whether a texture with holes has relief, which only comes from a resource pack
     * ({@link SurfaceHeights} gives it none).
     */
    record Texels(int width, int height, List<byte[]> levels, byte @Nullable [] depth, boolean hasReliefInHoles) {
        static int sizeAt(int size, int level) {
            return Math.max(size >> level, 1);
        }
    }

    /** {@code texels} is null if the blocks are the ones that were known. */
    record Result(KnownBlocks blocks, @Nullable Texels texels) {
    }

    private final Source source;
    private final Look look;
    private final int tags;
    private final long started = System.nanoTime();
    private volatile long ended;
    private final int atlasWidth;
    private final int atlasHeight;
    private final int levels;
    private final ResourceManager resources = Minecraft.getInstance().getResourceManager();
    private final CompletableFuture<Result> drawn;
    private final CompletableFuture<Result> finished;
    private volatile boolean isUnwanted;

    /** {@code known} are the blocks of a drawing with the same source and look, if there is one. */
    SurfaceDrawing(Source source, Look look, int tags, @Nullable KnownBlocks known) {
        this.source = source;
        this.look = look;
        this.tags = tags;
        GpuTexture texture = source.texture.texture();
        atlasWidth = texture.getWidth(0);
        atlasHeight = texture.getHeight(0);
        levels = texture.getMipLevels();
        drawn = CompletableFuture.supplyAsync(() -> draw(known), WORKERS);
        finished = drawn.thenApplyAsync(this::withLevels, WORKERS);
    }

    /** {@code tags} is how often they were loaded, as they may be read in here while that happens again. */
    boolean isOf(Source source, Look look, int tags) {
        return this.source.isSame(source) && this.look.equals(look) && this.tags == tags;
    }

    boolean isFinished() {
        return finished.isDone();
    }

    /** Only once it is finished. Throws what went wrong. */
    Result result() {
        return finished.join();
    }

    long milliseconds() {
        return (ended - started) / 1_000_000;
    }

    /** Returns once nothing reads the images of the sprites any more, which is within the time that one of them takes. */
    void cancel() {
        isUnwanted = true;
        drawn.handle((result, problem) -> null).join();
    }

    /**
     * Several at a time, on the threads of the pool this is called in. If one of them throws, the others are left out and this
     * throws the same, but not before all that had begun are done: a parallel stream by itself doesn't wait for them.
     */
    static <T> void forEachToTheEnd(Collection<T> items, Consumer<T> work) {
        var problem = new AtomicReference<Throwable>();

        items.parallelStream().forEach(item -> {
            if (problem.get() != null) {
                return;
            }

            try {
                work.accept(item);
            } catch (RuntimeException | Error thrown) {
                problem.compareAndSet(null, thrown);
            }
        });

        switch (problem.get()) {
            case RuntimeException thrown -> throw thrown;
            case Error thrown -> throw thrown;
            case null, default -> {
            }
        }
    }

    private void stopIfUnwanted() {
        if (isUnwanted) {
            throw new CancellationException();
        }
    }

    private Result withLevels(Result result) {
        Texels texels = result.texels;

        if (texels == null) {
            return result;
        }

        var all = new ArrayList<>(texels.levels);

        for (int level = 1; level < levels; level++) {
            stopIfUnwanted();
            all.add(SurfaceTexels.halve(Texels.sizeAt(atlasWidth, level - 1), Texels.sizeAt(atlasHeight, level - 1), all.getLast()));
        }

        ended = System.nanoTime();
        return new Result(result.blocks, new Texels(atlasWidth, atlasHeight, all, texels.depth, texels.hasReliefInHoles));
    }

    private Result draw(@Nullable KnownBlocks known) {
        Map<Identifier, Integer> edges = new HashMap<>();
        Map<Identifier, Usage> usages = findUsages(edges);
        var blocks = new KnownBlocks(usages, edges);

        if (blocks.equals(known)) {
            return new Result(known, null);
        }

        var texels = new byte[atlasWidth * atlasHeight * 4];
        Arrays.fill(texels, (byte) SurfaceTexels.MIDDLE);
        var depth = look.withDepth ? new byte[atlasWidth * atlasHeight * SurfaceTexels.DEPTH_BYTES] : null;
        var hasReliefInHoles = new AtomicBoolean();

        // finding the shapes in a texture takes a while, and no two sprites share a texel
        forEachToTheEnd(source.sprites.entrySet(), entry -> {
            stopIfUnwanted();
            Identifier name = entry.getKey();
            TextureAtlasSprite sprite = entry.getValue();
            SpriteContents contents = sprite.contents();
            int width = contents.width();
            int height = contents.height();
            float[] brightness = average(contents, width, height, SurfaceDrawing::brightness);
            float[] shine = average(source.shine.getSprite(name).contents(), width, height, color -> ARGB.red(color) / 255.0F);
            Usage usage = usages.getOrDefault(name, Usage.UNKNOWN);
            SurfaceMaterial material = usage.material;
            boolean withRelief = look.withDepth || look.softness > 0.0F;
            SurfaceMaps maps = SurfaceMaps.read(resources, name, width, height, withRelief);
            float[] heights = withRelief ? givenHeights(width, height, usage, maps, resources) : null;

            if (heights != null) {
                material = material.withGivenHeights();

                if (look.withDepth && hasHoles(contents, width, height)) {
                    hasReliefInHoles.set(true);
                }
            } else if (withRelief) {
                heights = SurfaceHeights.of(width, height, colors(contents, width, height), material);
            }

            byte[] surface = SurfaceTexels.create(width, height, brightness, shine, material,
                    new SurfaceTexels.Model(heights, maps.slopes(), maps.roughness(), look.softness));
            byte[] columns = look.withDepth ? SurfaceTexels.createDepth(width, height, heights, brightness, material) : null;
            int bits = edges.getOrDefault(name, 0);
            // the space around a sprite repeats its edge, so that smaller mip levels don't mix it with anything else
            int padding = ((TextureAtlasSpriteAccessor) sprite).lightwork$padding();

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

        return new Result(blocks, new Texels(atlasWidth, atlasHeight, List.of(texels), depth, hasReliefInHoles.get()));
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

        NativeImage image = ((SpriteContentsAccessor) contents).lightwork$originalImage();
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
    private Map<Identifier, Usage> findUsages(Map<Identifier, Integer> edges) {
        var usages = new HashMap<Identifier, Usage>();
        Set<BlockStateModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var parts = new ArrayList<BlockStateModelPart>();
        RandomSource random = RandomSource.create(0);
        var offenders = new Offenders<Identifier>("its textures get a common surface", block -> "The model of the block " + block);

        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            Usage usage = usageOf(block);
            stopIfUnwanted();

            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BlockStateModel model = source.models.get(state);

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

    private void useFluid(Map<Identifier, Usage> usages, Fluid fluid, Block block) {
        var model = source.fluids.get(fluid.defaultFluidState());

        for (Material.Baked sprite : new Material.Baked[] {model.stillMaterial(), model.flowingMaterial(), model.overlayMaterial()}) {
            if (sprite != null) {
                usages.put(sprite.sprite().contents().name(), usageOf(block));
            }
        }
    }

    private Usage usageOf(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        SurfaceMaterial usual = SurfaceMaterial.of(block);
        SurfaceMaterial material = usual.adjusted(look.relief.get(usual.kind()), look.roughness.get(usual.kind()));
        SurfaceFiles.Change change = source.changes.get(id);

        return change == null ? new Usage(material, null) : new Usage(change.apply(material), change.heights());
    }
}
