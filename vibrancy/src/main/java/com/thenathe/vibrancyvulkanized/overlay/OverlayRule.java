package com.thenathe.vibrancyvulkanized.overlay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * How a sprite of the material or transmission atlas is worked out from the block's texture. The layers are painted over
 * each other in the order of the file, on a black sprite for the material atlas and on the block's own texture for the
 * transmission atlas. The format is described in {@code docs/changes/generated-textures.md}.
 *
 * @param coversHoles whether transparent parts of the texture count as well, which makes the whole sprite opaque
 * @param isAnimated whether every frame of the texture gets its own, or only the first is used
 */
record OverlayRule(boolean coversHoles, boolean isAnimated, List<Layer> layers) {
    /** Paints nothing. */
    static final OverlayRule NONE = new OverlayRule(false, false, List.of());

    /** Values from {@code min} up to, but not including, {@code max}. The largest value there is counts as part of a range up to it. */
    record Range(double min, double max) {
        static final Range ALL = new Range(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);

        boolean contains(double value) {
            return value >= min && value < max;
        }
    }

    /** Which texels a layer covers. Everything is relative, so that it still fits when a resource pack changes the texture. */
    record Selection(Range brightness, Range saturation, Range hue, Range alpha, @Nullable Mask mask) {
        static final Selection ALL = new Selection(Range.ALL, Range.ALL, Range.ALL, Range.ALL, null);
    }

    /** A drawing that was made by hand, for shapes the texture's colours don't give away. */
    record Mask(int width, int height, boolean[] texels) {
        /** With {@code x} and {@code y} from 0 to 1. */
        boolean contains(double x, double y) {
            return texels[(int) (y * height) * width + (int) (x * width)];
        }
    }

    /**
     * A value for each brightness: evenly spaced from the darkest texel of the texture to the brightest one, with straight
     * lines between them. Just one if it is the same everywhere.
     */
    record Curve(double[] values) {
        double at(double brightness) {
            double position = brightness * (values.length - 1);
            int below = Math.min((int) position, values.length - 1);
            int above = Math.min(below + 1, values.length - 1);
            return values[below] + (values[above] - values[below]) * (position - below);
        }
    }

    /** One curve for red, green, blue and alpha each, null for channels that stay as they are. */
    record Layer(Selection selection, @Nullable Curve[] channels) {
    }

    private static final int CHANNELS = 4;

    static OverlayRule parse(JsonObject json) {
        var layers = new ArrayList<Layer>();

        for (JsonElement layer : json.getAsJsonArray("layers")) {
            layers.add(parseLayer(layer.getAsJsonObject()));
        }

        return new OverlayRule(isSet(json, "holes"), isSet(json, "animated"), List.copyOf(layers));
    }

    private static boolean isSet(JsonObject json, String name) {
        return json.has(name) && json.get(name).getAsBoolean();
    }

    private static Layer parseLayer(JsonObject json) {
        Selection selection = Selection.ALL;

        if (json.has("where")) {
            JsonObject where = json.getAsJsonObject("where");
            selection = new Selection(
                    parseRange(where, "brightness", 1),
                    parseRange(where, "saturation", 1),
                    parseRange(where, "hue", 360),
                    parseRange(where, "alpha", 1),
                    where.has("mask") ? parseMask(where.getAsJsonArray("mask")) : null
            );
        }

        var channels = new Curve[CHANNELS];

        if (json.has("color")) {
            parseColors(json.get("color"), channels);
        }

        if (json.has("shine")) {
            channels[0] = parseCurve(json.get("shine"));
        }

        if (json.has("glow")) {
            channels[1] = parseCurve(json.get("glow"));
        }

        return new Layer(selection, channels);
    }

    private static Range parseRange(JsonObject where, String name, double largest) {
        if (!where.has(name)) {
            return Range.ALL;
        }

        JsonArray range = where.getAsJsonArray(name);

        if (range.size() != 2) {
            throw new JsonParseException(name + " needs a smallest and a largest value");
        }

        double max = range.get(1).getAsDouble();
        return new Range(range.get(0).getAsDouble(), max >= largest ? Double.POSITIVE_INFINITY : max);
    }

    private static Mask parseMask(JsonArray rows) {
        int height = rows.size();
        int width = height == 0 ? 0 : rows.get(0).getAsString().length();

        if (width == 0) {
            throw new JsonParseException("The mask is empty");
        }

        var texels = new boolean[width * height];

        for (int y = 0; y < height; y++) {
            String row = rows.get(y).getAsString();

            if (row.length() != width) {
                throw new JsonParseException("Row " + y + " of the mask has another length than the first");
            }

            for (int x = 0; x < width; x++) {
                texels[y * width + x] = row.charAt(x) == '#';
            }
        }

        return new Mask(width, height, texels);
    }

    private static Curve parseCurve(JsonElement json) {
        if (!json.isJsonArray()) {
            return new Curve(new double[] {json.getAsDouble()});
        }

        var values = new double[json.getAsJsonArray().size()];

        if (values.length == 0) {
            throw new JsonParseException("A curve needs at least one value");
        }

        for (int i = 0; i < values.length; i++) {
            values[i] = json.getAsJsonArray().get(i).getAsDouble();
        }

        return new Curve(values);
    }

    /** One or more colours as {@code #RRGGBB} or {@code #RRGGBBAA}. Without alpha that of the texture stays. */
    private static void parseColors(JsonElement json, Curve[] channels) {
        var colors = new ArrayList<String>();

        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(color -> colors.add(color.getAsString()));
        } else {
            colors.add(json.getAsString());
        }

        int length = colors.isEmpty() ? 0 : colors.getFirst().length();

        if (length != 7 && length != 9) {
            throw new JsonParseException("Colours have to be written as #RRGGBB or #RRGGBBAA");
        }

        for (int channel = 0; channel < (length - 1) / 2; channel++) {
            var values = new double[colors.size()];

            for (int i = 0; i < values.length; i++) {
                if (colors.get(i).length() != length) {
                    throw new JsonParseException("Either all colours have an alpha or none");
                }

                values[i] = Integer.parseInt(colors.get(i).substring(channel * 2 + 1, channel * 2 + 3), 16);
            }

            channels[channel] = new Curve(values);
        }
    }
}
