package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.Unit;
import org.jspecify.annotations.Nullable;

/**
 * Block and item models of the first loading screen, which the title doesn't need. They go on loading behind it, and whoever
 * asks for one before they are ready waits for all of them. A later change of resource packs loads them as the game does.
 */
public final class LateModels {
    private static final Counter FINISHED_LATE = Counter.of("client.late_models.finished_late");
    private static final Counter WAITED = Counter.of("client.late_models.waited");
    /** Read by other threads too, which only ever find it empty in a world. */
    private static volatile @Nullable LateModels pending;

    /** The game's own last step, that puts all models in place at once. */
    private final CompletableFuture<Runnable> lastStep = new CompletableFuture<>();
    private @Nullable CompletableFuture<Void> loading;

    /** The way the game loads them, with its two ways to come back to the render thread. */
    public interface Loader {
        CompletableFuture<Void> load(PreparationBarrier barrier, Executor lastStep);
    }

    private LateModels() {
    }

    /**
     * Has the models load without the loading screen waiting for them. {@code withoutModels} sets what other resources need of
     * the models on that screen, for when they are late.
     */
    public static CompletableFuture<Void> start(PreparationBarrier barrier, Executor renderThread, Loader loader, Runnable withoutModels) {
        LateModels models = new LateModels();
        models.loading = loader.load(new PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                return CompletableFuture.completedFuture(prepared);
            }
        }, models.lastStep::complete);
        models.loading.whenComplete((nothing, problem) -> {
            if (problem != null) {
                models.lastStep.completeExceptionally(problem);
            }
        });
        pending = models;
        return barrier.wait(Unit.INSTANCE).thenAcceptAsync(unit -> {
            if (models.lastStep.isDone()) {
                models.finish();
            } else {
                withoutModels.run();
                models.lastStep.whenComplete((step, problem) -> Minecraft.getInstance().execute(models::finishLate));
            }
        }, renderThread);
    }

    /** Before anything is read from the models. */
    public static void need() {
        LateModels models = pending;
        // the threads that load them mustn't wait for themselves
        if (models != null && RenderSystem.isOnRenderThread()) {
            if (!models.lastStep.isDone()) {
                WAITED.add();
            }
            models.finishOrLoadAgain();
        }
    }

    /** Before the resource packs or textures they are made from are closed. They aren't needed then, or are loaded again. */
    public static void waitAndForget() {
        LateModels models = pending;
        if (models != null) {
            pending = null;
            models.lastStep.handle((step, problem) -> null).join();
        }
    }

    public static boolean areLoading() {
        return pending != null;
    }

    private void finishLate() {
        if (pending == this) {
            FINISHED_LATE.add();
            finishOrLoadAgain();
        }
    }

    /** With the loading screen gone, the game's own way back from broken resource packs is to load all of them again. */
    private void finishOrLoadAgain() {
        try {
            finish();
        } catch (CompletionException problem) {
            StartupRows.LATE_MODELS.fail("models did not load: " + problem.getCause());
            Minecraft.getInstance().reloadResourcePacks();
        }
    }

    private void finish() {
        if (pending == this) {
            pending = null;
            lastStep.join().run();
            loading.join();
        }
    }
}
