package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.lightwork.engine.core.Counter;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * The bars of one of the game's charts as a single thing to draw. The game adds each as a rectangle of its own, up to a
 * thousand, and looks through all before it to find what it has to be drawn on top of. Render thread only.
 */
public final class ChartBars {
    /** Left, top, right, bottom and colour. */
    private static final int NUMBERS = 5;
    private static final int REMEMBERED_TIMES = 1000;

    private static final Counter BARS = Counter.of("profiler.lighter_charts.bars");
    private static final Counter TEXTS = Counter.of("profiler.lighter_charts.texts_kept");

    private static final String[] times = new String[REMEMBERED_TIMES];
    private static @Nullable IntArrayList bars;

    private record Element(Matrix3x2fc pose, int[] bars, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer vertices) {
            for (int bar = 0; bar < bars.length; bar += NUMBERS) {
                int left = bars[bar];
                int top = bars[bar + 1];
                int right = bars[bar + 2];
                int bottom = bars[bar + 3];
                int color = bars[bar + 4];
                vertices.addVertexWith2DPose(pose, left, top).setColor(color);
                vertices.addVertexWith2DPose(pose, left, bottom).setColor(color);
                vertices.addVertexWith2DPose(pose, right, bottom).setColor(color);
                vertices.addVertexWith2DPose(pose, right, top).setColor(color);
            }
        }

        @Override
        public GuiPipeline pipeline() {
            return GuiPipeline.DEFAULT;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public @Nullable ScreenRectangle scissorArea() {
            return null;
        }
    }

    private ChartBars() {
    }

    /** From here on the bars of a chart are collected. */
    public static void begin() {
        bars = ChartRows.LIGHTER_CHARTS.isActive() ? new IntArrayList() : null;
    }

    /** Whether the bar was added to the others, and needn't be drawn. */
    public static boolean add(int x0, int y0, int x1, int y1, int color) {
        if (bars == null) {
            return false;
        }
        // one without height has nothing to show, and the game turns those around that are upside down
        if (x0 != x1 && y0 != y1) {
            bars.add(Math.min(x0, x1));
            bars.add(Math.min(y0, y1));
            bars.add(Math.max(x0, x1));
            bars.add(Math.max(y0, y1));
            bars.add(color);
        }
        return true;
    }

    /** Draws those that were collected. */
    public static void end(GuiGraphicsExtractor graphics) {
        IntArrayList collected = bars;
        bars = null;
        if (collected == null || collected.isEmpty()) {
            return;
        }
        BARS.add(collected.size() / NUMBERS);
        int[] numbers = collected.toIntArray();
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        graphics.guiRenderState.addGuiElement(new Element(pose, numbers, boundsOf(numbers).transformMaxBounds(pose)));
    }

    private static ScreenRectangle boundsOf(int[] numbers) {
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (int bar = 0; bar < numbers.length; bar += NUMBERS) {
            left = Math.min(left, numbers[bar]);
            top = Math.min(top, numbers[bar + 1]);
            right = Math.max(right, numbers[bar + 2]);
            bottom = Math.max(bottom, numbers[bar + 3]);
        }
        return new ScreenRectangle(left, top, right - left, bottom - top);
    }

    /** The game's text for a number of milliseconds, which are few and come again in every frame. */
    public static String time(int millis, Supplier<String> original) {
        if (millis < 0 || millis >= REMEMBERED_TIMES || !ChartRows.LIGHTER_CHARTS.isActive()) {
            return original.get();
        }
        if (times[millis] == null) {
            times[millis] = original.get();
        } else {
            TEXTS.add();
        }
        return times[millis];
    }
}
