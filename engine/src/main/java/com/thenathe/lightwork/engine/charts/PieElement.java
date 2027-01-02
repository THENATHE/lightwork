package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * A pie of the size and shape of the game's profiler chart, drawn with the rest of the screen's rectangles. The game's own
 * needs a picture of its own to be drawn into, of which there is one.
 *
 * @param colors one for each slice
 */
record PieElement(Matrix3x2fc pose, int centerX, int centerY, Pie pie, List<Integer> colors, ScreenRectangle bounds) implements GuiElementRenderState {
    static final int HALF_HEIGHT = 62;
    private static final int HALF_BRIGHTNESS = 0xFF808080;
    /** The game has a corner for each 4 percent as well. */
    private static final double SHARE_OF_A_STEP = 0.04;

    static void add(GuiGraphicsExtractor graphics, int centerX, int centerY, Pie pie, List<Integer> colors) {
        if (pie.slices().isEmpty()) {
            return;
        }
        int radius = (int) Pie.RADIUS;
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle bounds = new ScreenRectangle(centerX - radius, centerY - HALF_HEIGHT, 2 * radius, 2 * HALF_HEIGHT + (int) Pie.THICKNESS)
                .transformMaxBounds(pose);
        graphics.guiRenderState.addGuiElement(new PieElement(pose, centerX, centerY, pie, colors, bounds));
    }

    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int index = 0; index < colors.size(); index++) {
            Pie.Slice slice = pie.slices().get(index);
            int color = colors.get(index);
            int steps = Mth.floor((slice.end() - slice.begin()) / SHARE_OF_A_STEP) + 1;
            int shade = ARGB.multiply(color, HALF_BRIGHTNESS);
            for (int step = 0; step < steps; step++) {
                double from = shareAt(slice, step, steps);
                double to = shareAt(slice, step + 1, steps);
                corner(vertices, 0.0F, 0.0F, color);
                edge(vertices, from, 0.0F, color);
                edge(vertices, to, 0.0F, color);
                edge(vertices, to, 0.0F, color);
                if (Pie.downAt(from) + Pie.downAt(to) >= 0.0F) {
                    // the side that faces the player
                    edge(vertices, from, 0.0F, shade);
                    edge(vertices, from, Pie.THICKNESS, shade);
                    edge(vertices, to, Pie.THICKNESS, shade);
                    edge(vertices, to, 0.0F, shade);
                }
            }
        }
    }

    private static double shareAt(Pie.Slice slice, int step, int steps) {
        return slice.begin() + (slice.end() - slice.begin()) * step / steps;
    }

    private void edge(VertexConsumer vertices, double share, float lower, int color) {
        corner(vertices, Pie.acrossAt(share), Pie.downAt(share) + lower, color);
    }

    private void corner(VertexConsumer vertices, float x, float y, int color) {
        vertices.addVertexWith2DPose(pose, centerX + x, centerY + y).setColor(color);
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
