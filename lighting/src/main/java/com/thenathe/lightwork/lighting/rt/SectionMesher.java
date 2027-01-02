package com.thenathe.lightwork.lighting.rt;

import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns chunk sections into quads on background threads, with the game's own section compiler. The terrain the game
 * (or Sodium) draws is left alone: neither renderer meshes what the camera has not seen, which a shadow needs all the
 * same, and both mesh again for every light change, which a shadow does not.
 *
 * <p>The compiler keeps nothing from one section to the next but what it has for each thread, as the game runs it on many
 * at once too. Only the buffers it writes to have to be a thread's own.
 */
final class SectionMesher {
    /** {@code hasSurfaceData} is whether the mesh was asked to come with what bounced light and reflections need. */
    record Result(long section, long version, SectionMesh mesh, boolean hasSurfaceData) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork lighting ray tracing");

    /** Enough to fill the surroundings of the camera in a moment, and few enough to leave most of the processor to the game. */
    static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() / 3, 1, 3);

    private final AtomicInteger startedThreads = new AtomicInteger();
    private final ExecutorService workers = Executors.newFixedThreadPool(THREADS, task -> {
        Thread thread = new Thread(task, "Lightwork lighting section mesher " + startedThreads.incrementAndGet());
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        return thread;
    });
    /** Also the lock that keeps {@code closed} from being set between checking it and adding a mesh. */
    private final ArrayDeque<Result> finished = new ArrayDeque<>();
    private final SectionCompiler compiler;
    private final @Nullable SurfaceCollector surfaceCollector;
    private final boolean collectsLooks;
    /** Those that no thread is using, which is also their lock. */
    private final ArrayDeque<SectionBufferBuilderPack> idleBuffers = new ArrayDeque<>();
    private final LongAdder nanoseconds = new LongAdder();
    private final AtomicInteger meshed = new AtomicInteger();
    private volatile boolean closed;

    /** {@code collectsSurfaces} is for global illumination and {@code collectsLooks} for reflections, shadows need neither. */
    SectionMesher(Minecraft client, boolean collectsSurfaces, boolean collectsLooks) {
        this.collectsLooks = collectsLooks;
        this.surfaceCollector = collectsSurfaces ? new SurfaceCollector() : null;
        // No smooth lighting: it is the slowest part of meshing and only changes vertex colours.
        compiler = new SectionCompiler(false, client.options.cutoutLeaves().get(), client.getModelManager().getBlockStateModelSet(),
                client.getModelManager().getFluidStateModelSet(), client.getBlockColors());
    }

    /** {@code withSurfaceData} leaves out what only bounced light and reflections need, for a section that only casts shadows. */
    void submit(long section, long version, RenderSectionRegion region, boolean withSurfaceData) {
        workers.execute(() -> {
            if (closed) {
                return;
            }
            long start = System.nanoTime();
            SectionMesh mesh = mesh(section, region, withSurfaceData);
            nanoseconds.add(System.nanoTime() - start);
            meshed.incrementAndGet();
            synchronized (finished) {
                if (closed) {
                    mesh.free();
                } else {
                    finished.add(new Result(section, version, mesh, withSurfaceData));
                }
            }
        });
    }

    private SectionMesh mesh(long section, RenderSectionRegion region, boolean withSurfaceData) {
        SectionCompiler.Results results = null;
        SectionBufferBuilderPack buffers = takeBuffers();
        try {
            results = compiler.compile(SectionPos.of(section), region, VertexSorting.DISTANCE_TO_ORIGIN, buffers);
            BlockPos origin = SectionPos.of(section).origin();
            boolean withLooks = collectsLooks && withSurfaceData;
            SectionSurfaces.Builder surfaces = surfaceCollector == null || !withSurfaceData ? null : new SectionSurfaces.Builder();
            SectionMesh mesh = SectionMesh.decode(results.renderedLayers, region, origin,
                    surfaces == null ? null : surfaceCollector.into(surfaces), withLooks ? new SectionLooks() : null);
            if (surfaces != null) {
                mesh.surfaces = surfaceCollector.complete(region, origin, surfaces);
            }
            if (withLooks) {
                mesh.light = SectionLooks.readLight(region, origin);
            }
            return mesh;
        } catch (Throwable problem) {
            // errors as well, the terrain would wait forever for a section without a result
            LOGGER.warn("Section {} casts no ray traced shadows, it could not be meshed", SectionPos.of(section), problem);
            return SectionMesh.empty();
        } finally {
            if (results != null) {
                results.release();
            }
            buffers.discardAll();
            giveBack(buffers);
        }
    }

    private SectionBufferBuilderPack takeBuffers() {
        synchronized (idleBuffers) {
            SectionBufferBuilderPack buffers = idleBuffers.poll();
            return buffers != null ? buffers : new SectionBufferBuilderPack();
        }
    }

    private void giveBack(SectionBufferBuilderPack buffers) {
        synchronized (idleBuffers) {
            if (!closed) {
                idleBuffers.add(buffers);
                return;
            }
        }
        buffers.close();
    }

    boolean hasFinished() {
        synchronized (finished) {
            return !finished.isEmpty();
        }
    }

    boolean hasFinished(Predicate<Result> isWanted) {
        synchronized (finished) {
            return finished.stream().anyMatch(isWanted);
        }
    }

    /**
     * Takes those of the meshes that are {@code wanted}, in the order they were finished, for as long as they have no more
     * than {@code quads} together. Always one if there is any.
     */
    List<Result> takeFinished(int quads, int sections, Predicate<Result> wanted) {
        List<Result> results = new ArrayList<>();
        int taken = 0;
        synchronized (finished) {
            for (Iterator<Result> iterator = finished.iterator(); iterator.hasNext() && results.size() < sections; ) {
                Result result = iterator.next();
                if (!wanted.test(result)) {
                    continue;
                }
                taken += result.mesh().quadsWithPlants();
                if (!results.isEmpty() && taken > quads) {
                    break;
                }
                results.add(result);
                iterator.remove();
            }
        }
        return results;
    }

    int meshed() {
        return meshed.get();
    }

    double averageMilliseconds() {
        return meshed() == 0 ? 0.0 : nanoseconds.sum() / 1.0e6 / meshed();
    }

    /** Returns at once. What is still being meshed is thrown away by its thread, which then ends. */
    void close() {
        synchronized (finished) {
            closed = true;
            finished.forEach(result -> result.mesh().free());
            finished.clear();
        }
        synchronized (idleBuffers) {
            idleBuffers.forEach(SectionBufferBuilderPack::close);
            idleBuffers.clear();
        }
        workers.shutdown();
    }
}
