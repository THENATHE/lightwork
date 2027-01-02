package com.thenathe.lightwork.render.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.render.RenderSettingsAccess;
import com.thenathe.lightwork.render.api.RenderEvents;
import com.thenathe.lightwork.render.frame.FrameState;
import com.thenathe.lightwork.render.timing.AbTiming;
import net.minecraft.util.profiling.Zone;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The post chain: every pass that runs after the level, in {@link PostSlot} order. The world stage
 * runs when the level is finished (from {@code RenderEvents.AFTER_LEVEL}), the final stage after
 * the hand and screen overlays, before the HUD. Streams add their passes with {@link #register}
 * during client start-up.
 */
public final class PostPassChain {
    private static final Map<PostSlot, List<PostPass>> PASSES = new EnumMap<>(PostSlot.class);
    /** {@link PostSlot#values} copies its array on every call, and the chain runs twice a frame. */
    private static final PostSlot[] SLOTS = PostSlot.values();
    private static final PostContext CONTEXT = new PostContext();
    private static boolean worldStageRan;
    /** The slot whose passes already ran this frame, before the world stage. */
    private static @Nullable PostSlot ranEarly;
    private static long lastErrorMillis;

    private PostPassChain() {
    }

    /** The context the chain's passes draw with; for a pass's own follow-up outside the chain. */
    public static PostContext context() {
        return CONTEXT;
    }

    /** Hooks the world stage to the end of the level. Called once at client start. */
    public static void install() {
        RenderEvents.AFTER_LEVEL.register(PostPassChain::runWorldStage);
    }

    /** Adds a pass to a slot. Passes in the same slot run in the order they were registered. */
    public static synchronized void register(PostSlot slot, PostPass pass) {
        PASSES.computeIfAbsent(slot, key -> new ArrayList<>()).add(pass);
    }

    /** The level is finished and nothing else is drawn yet. */
    public static void runWorldStage(RenderTarget mainTarget, FrameState frame) {
        PostTimings.startFrame();
        run(PostSlot.Stage.WORLD, mainTarget, frame);
        ranEarly = null;
        worldStageRan = true;
    }

    /**
     * Runs a world slot's passes now, with the level finished but its prepared draws not yet let go, and not again in this frame's
     * world stage: for what of the level has to be drawn over them ({@code ParticlesOverMist}).
     */
    public static void runEarly(PostSlot slot, RenderTarget mainTarget, FrameState frame) {
        if (mainTarget.getColorTexture() == null) {
            return;
        }
        CONTEXT.begin(mainTarget, frame, RenderSettingsAccess.current(), slot.stage());
        WorkNames.run("Lightwork", () -> runSlot(slot));
        ranEarly = slot;
    }

    /** The hand and the screen overlays are drawn; the HUD is next. Only after a world stage. */
    public static void runFinalStage(RenderTarget mainTarget, FrameState frame) {
        if (!worldStageRan) {
            return;
        }
        worldStageRan = false;
        WorkNames.run("Lightwork", () -> run(PostSlot.Stage.FINAL, mainTarget, frame));
        AbTiming.afterFinalStage();
    }

    private static void run(PostSlot.Stage stage, RenderTarget mainTarget, FrameState frame) {
        if (mainTarget.getColorTexture() == null) {
            return;
        }
        CONTEXT.begin(mainTarget, frame, RenderSettingsAccess.current(), stage);
        for (PostSlot slot : SLOTS) {
            if (slot.stage() == stage && slot != ranEarly) {
                runSlot(slot);
            }
        }
    }

    private static void runSlot(PostSlot slot) {
        List<PostPass> passes = PASSES.get(slot);
        if (passes == null) {
            return;
        }
        PostTimings.begin(slot.ordinal());
        for (PostPass pass : passes) {
            try (Zone ignored = WorkNames.zone(slot.workName())) {
                pass.draw(CONTEXT);
            } catch (RuntimeException error) {
                // Passes report their own failures on their settings rows; this only keeps one
                // broken pass from stopping the rest of the chain, and the log readable.
                long now = System.currentTimeMillis();
                if (now - lastErrorMillis > 5_000L) {
                    lastErrorMillis = now;
                    LightworkClient.LOG.error("Post pass in {} failed", slot, error);
                }
            }
        }
        PostTimings.end(slot.ordinal());
    }
}
