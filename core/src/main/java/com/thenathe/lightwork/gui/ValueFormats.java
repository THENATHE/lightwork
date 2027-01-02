package com.thenathe.lightwork.gui;

import com.thenathe.lightwork.config.ValueFormat;
import com.thenathe.lightwork.render.feature.upscale.RenderScale;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Turns option numbers into the text on sliders and in the description. */
public final class ValueFormats {
    private ValueFormats() {
    }

    public static Component format(ValueFormat format, double value) {
        return switch (format) {
            case PLAIN -> Component.literal(trimmed(value));
            case PERCENT -> Component.literal(Math.round(value * 100) + "%");
            case SIGNED_PERCENT -> Component.literal(signed(Math.round(value * 100)) + "%");
            case DEGREES -> Component.literal(signed(Math.round(value)) + "°");
            case STOPS -> Component.translatable("lightwork.format.stops", signedDecimal(value));
            case BLOCKS -> Component.translatable(value == 1.0 ? "lightwork.format.block" : "lightwork.format.blocks", trimmed(value));
            case BLOCK_SQUARE -> Component.translatable("lightwork.format.block_square", trimmed(value));
            case ANGLE -> Component.literal(trimmed(value) + "°");
            case SECONDS -> Component.translatable("lightwork.format.seconds", trimmed(value));
            case RENDER_SCALE -> renderScale((int) Math.round(value));
            case NITS -> Component.translatable("lightwork.format.nits", trimmed(value));
            case FRAMES -> Component.translatable(value == 1.0 ? "lightwork.format.frame" : "lightwork.format.frames", trimmed(value));
            case PIXELS -> Component.translatable(value == 1.0 ? "lightwork.format.pixel" : "lightwork.format.pixels", trimmed(value));
        };
    }

    private static Component renderScale(int percent) {
        String point = RenderScale.namedPoint(percent);
        return point == null
            ? Component.literal(percent + "%")
            : Component.translatable("lightwork.format.render_scale_named", percent,
                Component.translatable("lightwork.render_scale." + point.toLowerCase(Locale.ROOT)));
    }

    private static String trimmed(double value) {
        if (value == Math.rint(value)) {
            return Long.toString(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "");
    }

    private static String signed(long value) {
        return value > 0 ? "+" + value : Long.toString(value);
    }

    private static String signedDecimal(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
        if (text.equals("-0")) {
            text = "0";
        }
        return value > 0.0001 ? "+" + text : text;
    }
}
