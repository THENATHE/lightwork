package com.thenathe.vibrancyvulkanized.overlay;

/**
 * Applies an {@link OverlayRule} to a texture. Only depends on what it is given, so the result is the same on every start.
 */
final class OverlayPainter {
    private OverlayPainter() {
    }

    /**
     * Texels are ARGB. The image consists of frames of the given size, which a {@link OverlayRule.Mask} is repeated for.
     *
     * @param keepsTexture whether layers are painted on the texture itself, or on black with only the texture's holes
     */
    static int[] paint(int[] texture, int width, int frameWidth, int frameHeight, OverlayRule rule, boolean keepsTexture) {
        double darkest = Double.POSITIVE_INFINITY;
        double brightest = Double.NEGATIVE_INFINITY;

        for (int color : texture) {
            // what is under a hole can be anything, the game even changes it while it makes mip levels
            if (color >>> 24 != 0) {
                double brightness = brightness(color);
                darkest = Math.min(darkest, brightness);
                brightest = Math.max(brightest, brightness);
            }
        }

        var result = new int[texture.length];

        for (int index = 0; index < texture.length; index++) {
            int color = texture[index];
            boolean isHole = color >>> 24 == 0;

            if (isHole) {
                color = 0;
            }

            if (isHole && !rule.coversHoles()) {
                continue;
            }

            double brightness = isHole || brightest <= darkest ? 0 : (brightness(color) - darkest) / (brightest - darkest);
            double x = (index % width % frameWidth + 0.5) / frameWidth;
            double y = (index / width % frameHeight + 0.5) / frameHeight;
            int painted = keepsTexture ? color : 0xFF000000;

            for (OverlayRule.Layer layer : rule.layers()) {
                if (covers(layer.selection(), color, brightness, x, y)) {
                    painted = paint(painted, layer.channels(), brightness);
                }
            }

            result[index] = painted;
        }

        return result;
    }

    /** Replaces how shiny an image is with that of a single frame, 0 to 255 for each texel. Holes stay holes. */
    static void shine(int[] image, int[] shine) {
        for (int index = 0; index < image.length; index++) {
            if (image[index] >>> 24 != 0) {
                image[index] = image[index] & ~(0xFF << 16) | shine[index % shine.length] << 16;
            }
        }
    }

    private static int paint(int color, OverlayRule.Curve[] channels, double brightness) {
        for (int channel = 0; channel < channels.length; channel++) {
            if (channels[channel] != null) {
                // red, green, blue, alpha
                int shift = channel == 3 ? 24 : 16 - channel * 8;
                int value = (int) Math.round(Math.clamp(channels[channel].at(brightness), 0.0, 255.0));
                color = color & ~(0xFF << shift) | value << shift;
            }
        }

        return color;
    }

    private static boolean covers(OverlayRule.Selection selection, int color, double brightness, double x, double y) {
        return selection.brightness().contains(brightness)
                && selection.saturation().contains(saturation(color))
                && selection.hue().contains(hue(color))
                && selection.alpha().contains((color >>> 24) / 255.0)
                && (selection.mask() == null || selection.mask().contains(x, y));
    }

    private static double brightness(int color) {
        return 0.299 * red(color) + 0.587 * green(color) + 0.114 * blue(color);
    }

    /** From 0 for grey to 1. */
    private static double saturation(int color) {
        int max = Math.max(red(color), Math.max(green(color), blue(color)));
        int min = Math.min(red(color), Math.min(green(color), blue(color)));
        return max == 0 ? 0 : (max - min) / (double) max;
    }

    /** In degrees, with red at 0 and green at 120. Grey is 0 as well. */
    private static double hue(int color) {
        double red = red(color);
        double green = green(color);
        double blue = blue(color);
        double max = Math.max(red, Math.max(green, blue));
        double range = max - Math.min(red, Math.min(green, blue));

        if (range == 0) {
            return 0;
        }

        if (max == red) {
            return ((green - blue) / range + 6) % 6 * 60;
        }

        return max == green ? ((blue - red) / range + 2) * 60 : ((red - green) / range + 4) * 60;
    }

    private static int red(int color) {
        return color >> 16 & 0xFF;
    }

    private static int green(int color) {
        return color >> 8 & 0xFF;
    }

    private static int blue(int color) {
        return color & 0xFF;
    }
}
