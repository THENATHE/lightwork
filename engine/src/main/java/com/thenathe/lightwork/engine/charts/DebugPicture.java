package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debugchart.AbstractDebugChart;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.GuiProfilerChartRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * The debug screen as a picture. All its lines are put together, laid out and drawn {@link #PICTURES_A_SECOND} times a second
 * in place of once a frame, and the frames between show the last picture again. What the player switches or steers shows in the
 * next frame. The frame time chart isn't part of the picture, as it has a new bar in every frame.
 */
public final class DebugPicture {
    static final int PICTURES_A_SECOND = 30;
    private static final long NANOS_BETWEEN_PICTURES = 1_000_000_000L / PICTURES_A_SECOND;
    /** The size of a window is a lot of memory for something that isn't on the screen any more. */
    private static final long KEPT_UNUSED_NANOS = 5_000_000_000L;

    private static final Counter PICTURES = Counter.of("profiler.lighter_charts.pictures");
    private static final Counter FRAMES = Counter.of("profiler.lighter_charts.frames");

    /** What can't wait for the next picture. */
    private record Look(int width, int height, int guiScale, int debugScale, long entries, boolean hasFpsCharts, boolean hasNetworkCharts,
                        boolean hasProfilerChart, boolean hasGpuChart, String path, String gpuPath, @Nullable String picked, @Nullable String gpuPicked) {
        static Look now(Minecraft minecraft) {
            Window window = minecraft.getWindow();
            DebugScreenOverlay overlay = minecraft.getDebugOverlay();
            return new Look(window.getWidth(), window.getHeight(), window.getGuiScale(), minecraft.options.debugGuiScale().get(),
                    minecraft.debugEntries.getCurrentlyEnabledVersion(), overlay.showFpsCharts(), overlay.showNetworkCharts(), overlay.showProfilerChart(),
                    GpuChart.INSTANCE.isShown(), GamesChart.INSTANCE.path(), GpuChart.INSTANCE.path(), GamesChart.INSTANCE.highlight().name(),
                    GpuChart.INSTANCE.highlight().name());
        }
    }

    /** The frame time chart where the debug screen would have drawn it. */
    private record LiveChart(AbstractDebugChart chart, Matrix3x2f pose, int left, int width, int bottom) {
        void draw(GuiGraphicsExtractor graphics) {
            graphics.pose().pushMatrix();
            graphics.pose().mul(pose);
            chart.extractRenderState(graphics, left, width, bottom);
            graphics.pose().popMatrix();
        }
    }

    private static final PictureElements elements = new PictureElements();
    private static @Nullable GuiRenderer renderer;
    private static @Nullable RenderTarget target;
    private static @Nullable Look look;
    private static @Nullable LiveChart liveChart;
    private static List<ScreenRectangle> covered = List.of();
    private static boolean isExtracting;
    private static boolean isDrawing;
    private static boolean isWaitingToBeDrawn;
    private static long nextPicture;
    private static long lastUse;

    private DebugPicture() {
    }

    /**
     * Shows the debug screen, from the picture where that is possible.
     *
     * @param original draws the debug screen itself
     */
    public static void show(GuiGraphicsExtractor graphics, Consumer<GuiGraphicsExtractor> original) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isUsable(minecraft)) {
            original.accept(graphics);
            return;
        }
        FRAMES.add();
        long now = System.nanoTime();
        lastUse = now;
        Look newLook = Look.now(minecraft);
        if (now >= nextPicture || isWaitingToBeDrawn || !newLook.equals(look)) {
            fitTarget(minecraft, newLook);
            extract(minecraft, graphics, original);
            look = newLook;
            nextPicture = Math.max(nextPicture + NANOS_BETWEEN_PICTURES, now);
        }
        graphics.nextStratum();
        for (ScreenRectangle area : covered) {
            addToScreen(graphics, area, newLook);
        }
        if (liveChart != null) {
            graphics.nextStratum();
            liveChart.draw(graphics);
        }
    }

    /** A few pinned lines without the rest of the debug screen are drawn as ever. */
    private static boolean isUsable(Minecraft minecraft) {
        return ChartRows.LIGHTER_CHARTS.isActive() && !VulkanOnly.switchedOff() && minecraft.isGameLoadFinished()
                && minecraft.debugEntries.isOverlayVisible() && minecraft.getDebugOverlay().showDebugScreen()
                && minecraft.getWindow().getWidth() > 0 && minecraft.getWindow().getHeight() > 0;
    }

    private static void fitTarget(Minecraft minecraft, Look newLook) {
        RenderTarget screen = minecraft.gameRenderer.mainRenderTarget();
        if (target != null && target.width == newLook.width && target.height == newLook.height
                && target.getColorTexture().getFormat() == screen.getColorTexture().getFormat()) {
            return;
        }
        if (target != null) {
            target.destroyBuffers();
        }
        target = new TextureTarget("Debug screen", newLook.width, newLook.height, screen.getColorTexture().getFormat(), null);
    }

    private static void extract(Minecraft minecraft, GuiGraphicsExtractor graphics, Consumer<GuiGraphicsExtractor> original) {
        PICTURES.add();
        elements.reset();
        elements.begin(graphics.guiWidth(), graphics.guiHeight());
        liveChart = null;
        isExtracting = true;
        try {
            original.accept(new GuiGraphicsExtractor(minecraft, elements, graphics.mouseX(), graphics.mouseY()));
        } finally {
            isExtracting = false;
        }
        covered = elements.covered();
        isWaitingToBeDrawn = true;
    }

    /** Whether the frame time chart is left out of what is drawn now, to be drawn in every frame. */
    public static boolean keepsLive(AbstractDebugChart chart, GuiGraphicsExtractor graphics, int left, int width, int bottom) {
        if (isExtracting) {
            liveChart = new LiveChart(chart, new Matrix3x2f(graphics.pose()), left, width, bottom);
        }
        return isExtracting;
    }

    private static void addToScreen(GuiGraphicsExtractor graphics, ScreenRectangle area, Look size) {
        float across = (float) size.guiScale / size.width;
        float down = (float) size.guiScale / size.height;
        TextureSetup picture = TextureSetup.singleTexture(target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        // what is drawn onto nothing comes out multiplied with its alpha, and the picture has its first row at the bottom
        graphics.guiRenderState.addGuiElement(new BlitRenderState(GuiPipeline.TEXTURED_PREMULTIPLIED_ALPHA, picture, new Matrix3x2f(graphics.pose()),
                area.left(), area.top(), area.right(), area.bottom(), area.left() * across, area.right() * across,
                1.0F - area.top() * down, 1.0F - area.bottom() * down, -1, null));
    }

    /** Called right before the screen's own rectangles and text are drawn. */
    public static void drawIfNew() {
        if (isWaitingToBeDrawn && target != null) {
            isWaitingToBeDrawn = false;
            draw();
        } else if (target != null && System.nanoTime() - lastUse > KEPT_UNUSED_NANOS) {
            release();
        }
    }

    private static void draw() {
        if (renderer == null) {
            Minecraft minecraft = Minecraft.getInstance();
            renderer = new GuiRenderer(elements, minecraft.gameRenderer.featureRenderDispatcher(), List.of(new GuiProfilerChartRenderer()));
        }
        ProfilerFiller profiler = Profiler.get();
        profiler.push("debug");
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), GuiRenderer.CLEAR_COLOR);
        isDrawing = true;
        try {
            renderer.render();
        } finally {
            isDrawing = false;
        }
        renderer.endFrame();
        profiler.pop();
    }

    /** Where the game's drawing of a screen goes. */
    public static RenderTarget targetOr(RenderTarget screen) {
        return isDrawing ? target : screen;
    }

    /** Also before the graphics device closes. */
    public static void release() {
        if (renderer != null) {
            renderer.close();
            renderer = null;
        }
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
        elements.reset();
        liveChart = null;
        look = null;
        covered = List.of();
        isWaitingToBeDrawn = false;
    }
}
