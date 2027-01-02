package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorldPipelines;
import com.thenathe.lightwork.engine.client.StartupRows;
import com.thenathe.lightwork.engine.client.WorldOpening;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import com.thenathe.lightwork.mixin.render.PipelineCacheAccessor;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.feature.clouds.LayeredClouds;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.particles.ParticleSystem;
import com.thenathe.lightwork.render.feature.water.WaterRenderer;
import com.thenathe.lightwork.render.feature.weather.SkyEvents;
import com.thenathe.lightwork.render.gridrays.ShadowMaskPass;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Compiles pipelines on workers while a world loads, instead of in the middle of the frame that first draws with each of
 * them, which held that frame up for as long as the compiler took.
 *
 * <p>Which ones comes from two places: what Lightwork's features name themselves, and every pipeline that an
 * earlier session was drawn with ({@link EarlyPipelineList}), Sodium's and the game's among them. They are told apart by
 * what they are compiled from ({@link PipelineRecipe}) and not by the object, as many are only made when they are first
 * drawn with.
 *
 * <p>A pipeline that is asked for before its turn is compiled there and then, as the game does it; one that a worker is
 * busy with is waited for. After a resource reload in a world everything the session has needed is compiled again.
 */
public final class EarlyPipelines {
    private static final int WORKERS = 2;
    private static final AtomicInteger WORKER_NUMBER = new AtomicInteger();
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(WORKERS, WORKERS, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
        Thread worker = new Thread(task, "Lightwork pipelines " + WORKER_NUMBER.incrementAndGet());
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        return worker;
    });

    /** A game that crashes or is stopped from outside never leaves its world. */
    private static final int TICKS_BETWEEN_SAVES = 30 * 20;

    /** Sodium's terrain takes by far the longest of all. */
    private static final List<String> SODIUM_TERRAIN = List.of("sodium:pipeline/terrain_solid", "sodium:pipeline/terrain_cutout", "sodium:pipeline/terrain_translucent");
    private static final List<Supplier<List<PipelineRecipe>>> EXPECTED = List.of(
        EarlyPipelines::terrain, LightPost::recipes, SkyEvents::recipes, LayeredClouds::recipes, WaterRenderer::recipes, ShadowMaskPass::recipes,
        EarlyPipelines::ofModules, EarlyPipelines::ofModulesInOwnPasses, ParticleSystem::recipes);
    /** What was started for the current pipeline cache and not yet taken, by recipe. */
    private static final Map<String, Early> EARLY = new ConcurrentHashMap<>();
    /** What {@link #isReady} started, by the pipeline as the cache knows it. Render thread only, like all below. */
    private static final Map<PipelineCache.Key, Early> ASKED_FOR = new HashMap<>();
    private static final AtomicLong WORKED_NANOS = new AtomicLong();
    /** Set on a worker while it compiles something nobody has asked for yet. */
    private static final ThreadLocal<Boolean> AHEAD = ThreadLocal.withInitial(() -> false);

    // Render thread only.
    private static @Nullable EarlyPipelineList list;
    private static @Nullable ShaderTexts texts;
    /** Everything started or compiled for the current cache, so that nothing is compiled ahead of its time twice. */
    private static final Set<String> DONE = new HashSet<>();
    private static @Nullable PipelineCache cache;
    private static int ticksUnsaved;
    private static int taken;
    private static int waitedFor;
    /** The locations of those the game compiled itself, in the order it did. */
    private static final List<String> LEFT_TO_THE_GAME = new ArrayList<>();

    static {
        POOL.allowCoreThreadTimeOut(true);
    }

    private EarlyPipelines() {
    }

    /** One pipeline on its way: whoever claims it first compiles it. */
    private static final class Early {
        private final PipelineRecipe recipe;
        private final Predicate<RenderPipeline> isUsable;
        private final AtomicBoolean claimed = new AtomicBoolean();
        private final CompletableFuture<@Nullable CompiledRenderPipeline> result = new CompletableFuture<>();

        private Early(PipelineRecipe recipe, Predicate<RenderPipeline> isUsable) {
            this.recipe = recipe;
            this.isUsable = isUsable;
        }

        private void compile(PipelineBuilder builder, ShaderSource shaders) {
            if (!claimed.compareAndSet(false, true)) {
                return;
            }
            long started = System.nanoTime();
            CompiledRenderPipeline compiled = null;
            AHEAD.set(true);
            try {
                if (isUsable.test(recipe.pipeline())) {
                    compiled = builder.compilePipeline(recipe.pipeline(), recipe.subpass(), shaders).finishCompile();
                }
            } catch (RuntimeException failure) {
                // The game compiles it again when it is needed, and says what is wrong with it.
                LightworkClient.LOG.warn("Couldn't compile {} ahead of its time", recipe.pipeline().getLocation(), failure);
            } finally {
                AHEAD.set(false);
                WORKED_NANOS.addAndGet(System.nanoTime() - started);
                result.complete(compiled);
            }
        }
    }

    public static void register() {
        WorldOpening.expect("shaders", () -> EARLY.values().stream().allMatch(early -> early.result.isDone()));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> Minecraft.getInstance().execute(EarlyPipelines::start));
        ClientConfigurationConnectionEvents.INIT.register((listener, client) -> client.execute(EarlyPipelines::start));
        ClientTickEvents.END_LEVEL_TICK.register(level -> {
            if (++ticksUnsaved >= TICKS_BETWEEN_SAVES) {
                ticksUnsaved = 0;
                list().saveMeanwhile();
            }
        });
    }

    /**
     * If this thread compiles a pipeline that nothing is drawn with yet. If that fails, no feature is at fault: the pipeline
     * may never be needed, and if it is, the game compiles it again.
     */
    public static boolean aheadOfItsTime() {
        return AHEAD.get();
    }

    private static List<PipelineRecipe> terrain() {
        return SODIUM_TERRAIN.stream()
            .flatMap(location -> PipelineVariants.at(location).stream())
            .filter(pipeline -> !isForImprovedTransparency(pipeline))
            .map(EarlyPipelines::inLevel)
            .toList();
    }

    /** Sodium's translucent terrain for Improved Transparency shares the location of the usual one, but isn't drawn in the level's pass. */
    static boolean isForImprovedTransparency(RenderPipeline pipeline) {
        return pipeline.getShaderDefines().flags().contains("OIT");
    }

    private static List<PipelineRecipe> ofModules() {
        return WorldPipelines.expected().stream().flatMap(pipelines -> pipelines.get().stream()).map(EarlyPipelines::inLevel).toList();
    }

    private static List<PipelineRecipe> ofModulesInOwnPasses() {
        return WorldPipelines.expectedInOwnPass().stream().flatMap(pipelines -> pipelines.get().stream())
            .map(own -> new PipelineRecipe(own.pipeline(),
                own.target() == null ? PassLayouts.precompile(own.pipeline()) : PassLayouts.only(PassLayouts.color(own.target()))))
            .toList();
    }

    private static PipelineRecipe inLevel(RenderPipeline pipeline) {
        return new PipelineRecipe(pipeline, PassLayouts.level());
    }

    /** A resource reload has put a new cache in place. */
    public static void cacheReplaced(PipelineCache current) {
        dropUnused();
        texts = null;
        cache = current;
        DONE.clear();
        ASKED_FOR.clear();
        if (Minecraft.getInstance().level != null) {
            start();
        }
    }

    private static void start() {
        PipelineCache current = cache;
        if (current == null || VulkanOnly.switchedOff() || SafeStart.isOn() || !StartupRows.EARLY_SHADERS.isActive()) {
            return;
        }
        PipelineCacheAccessor parts = (PipelineCacheAccessor) current;
        for (PipelineCache.Key key : parts.lightwork$compiled().keySet()) {
            String line = PipelineRecipe.write(key.pipeline(), key.subpass());
            if (line != null) {
                DONE.add(line);
            }
        }
        // The lamps' pipelines go by these, and no frame has said them yet.
        LightworkRenderer.sayTorchShadows();
        for (Supplier<List<PipelineRecipe>> feature : EXPECTED) {
            try {
                for (PipelineRecipe recipe : feature.get()) {
                    start(parts, PipelineRecipe.write(recipe.pipeline(), recipe.subpass()), recipe);
                }
            } catch (RuntimeException failure) {
                LightworkClient.LOG.warn("Couldn't compile a feature's pipelines ahead of their time", failure);
            }
        }
        ShaderTexts texts = texts(parts.lightwork$shaders());
        list().entries().forEach((line, entry) -> {
            if (!DONE.contains(line)) {
                start(parts, line, PipelineRecipe.read(line), pipeline -> entry.shaders().equals(texts.hash(pipeline)));
            }
        });
    }

    private static ShaderTexts texts(ShaderSource shaders) {
        ShaderTexts known = texts;
        if (known == null || !known.isOf(shaders)) {
            known = new ShaderTexts(shaders);
            texts = known;
        }
        return known;
    }

    private static void start(PipelineCacheAccessor parts, @Nullable String line, @Nullable PipelineRecipe recipe) {
        start(parts, line, recipe, pipeline -> true);
    }

    /** {@code isUsable} is asked on the worker. */
    private static void start(PipelineCacheAccessor parts, @Nullable String line, @Nullable PipelineRecipe recipe, Predicate<RenderPipeline> isUsable) {
        ShaderSource shaders = parts.lightwork$shaders();
        if (line == null || recipe == null || !DONE.add(line)
            || recipe.pipeline().getShaders().entrySet().stream().anyMatch(shader -> shaders.getShader(shader.getValue(), shader.getKey()) == null)) {
            return;
        }
        Early early = new Early(recipe, isUsable);
        EARLY.put(line, early);
        PipelineBuilder builder = parts.lightwork$builder();
        POOL.execute(() -> early.compile(builder, shaders));
    }

    /**
     * On the render thread, for a pipeline the cache doesn't have: the one that was compiled ahead, or null if the game has
     * to compile it now.
     */
    public static @Nullable CompiledRenderPipeline take(PipelineBuilder builder, ShaderSource shaders, RenderPipeline pipeline,
                                                        RenderPassLayout.Subpass subpass) {
        PipelineCache current = cache;
        if (current == null || ((PipelineCacheAccessor) current).lightwork$shaders() != shaders) {
            return null;
        }
        String line = PipelineRecipe.write(pipeline, subpass);
        if (line == null) {
            return null;
        }
        if (Minecraft.getInstance().level != null) {
            list().needed(line, texts(shaders).hash(pipeline));
        }
        DONE.add(line);
        Early early = EARLY.remove(line);
        if (early == null || early.claimed.compareAndSet(false, true)) {
            if (Minecraft.getInstance().level != null) {
                LEFT_TO_THE_GAME.add(pipeline.getLocation().toString());
            }
            return null;
        }
        if (!early.result.isDone()) {
            waitedFor++;
        }
        CompiledRenderPipeline compiled = early.result.join();
        if (compiled != null) {
            taken++;
        } else {
            LEFT_TO_THE_GAME.add(pipeline.getLocation().toString());
        }
        return compiled;
    }

    /**
     * Whether a pipeline can be drawn with without holding up the frame. If it can't, a worker starts on it and the caller goes
     * on with what it has drawn with so far. True as well for those that nothing can be done for ahead of their time.
     */
    static boolean isReady(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        PipelineCache current = cache;
        if (current == null || isCompiled(pipeline, subpass) || !StartupRows.EARLY_SHADERS.isActive()) {
            return true;
        }
        PipelineCache.Key key = new PipelineCache.Key(pipeline, subpass);
        Early early = ASKED_FOR.get(key);
        if (early == null) {
            String line = PipelineRecipe.write(pipeline, subpass);
            if (line == null) {
                return true;
            }
            start((PipelineCacheAccessor) current, line, new PipelineRecipe(pipeline, subpass));
            early = EARLY.get(line);
            if (early == null) {
                return true;
            }
            ASKED_FOR.put(key, early);
        }
        return early.result.isDone();
    }

    static boolean isCompiled(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        PipelineCache current = cache;
        return current != null && ((PipelineCacheAccessor) current).lightwork$compiled().containsKey(new PipelineCache.Key(pipeline, subpass));
    }

    /** For QA: whether something is drawn with another pipeline until a worker is done. */
    public static boolean isWaitedFor() {
        return ASKED_FOR.values().stream().anyMatch(early -> !early.result.isDone());
    }

    /** A cache is about to let go of its pipelines and the shaders' text. A replaced one has nothing under way any more. */
    public static void closing(PipelineCache closed) {
        if (closed == cache) {
            dropUnused();
            ASKED_FOR.clear();
            texts = null;
            cache = null;
        }
    }

    /** Once this returns, no worker reads the current cache's shaders. */
    private static void dropUnused() {
        for (Early early : EARLY.values()) {
            if (!early.claimed.compareAndSet(false, true)) {
                CompiledRenderPipeline unused = early.result.join();
                if (unused != null) {
                    unused.close();
                }
            }
        }
        EARLY.clear();
    }

    public static void onWorldLeft() {
        list().save();
    }

    /** For the start-up log and QA. */
    public static String summary() {
        return taken + " pipelines compiled ahead on workers in " + TimeUnit.NANOSECONDS.toMillis(WORKED_NANOS.get()) + " ms were used so far, "
            + waitedFor + " of them waited for; " + EARLY.size() + " are left; the game compiled " + LEFT_TO_THE_GAME.size()
            + " itself in the frames of a world that first drew with them";
    }

    /** For QA: the pipelines that held up a frame of a world, by location, and those that were compiled ahead and not drawn with yet. */
    public static Map<String, List<String>> locationsForQa() {
        return Map.of("compiledInFrames", List.copyOf(LEFT_TO_THE_GAME),
            "notUsedYet", EARLY.values().stream().map(early -> early.recipe.pipeline().getLocation().toString()).sorted().toList());
    }

    private static EarlyPipelineList list() {
        EarlyPipelineList known = list;
        if (known == null) {
            Path file = DataFolder.in(FabricLoader.getInstance().getGameDir()).resolve("pipelines.txt");
            String mods = FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
                .sorted().collect(Collectors.joining(", "));
            known = new EarlyPipelineList(file, mods);
            list = known;
        }
        return known;
    }
}
