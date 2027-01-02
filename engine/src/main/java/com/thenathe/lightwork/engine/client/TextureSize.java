package com.thenathe.lightwork.engine.client;

/** The largest width of a texture, in pixels. */
public enum TextureSize {
    PIXELS_16(16),
    PIXELS_32(32),
    PIXELS_64(64),
    PIXELS_128(128),
    PIXELS_256(256),
    PIXELS_512(512);

    private final int pixels;

    TextureSize(int pixels) {
        this.pixels = pixels;
    }

    public int pixels() {
        return pixels;
    }
}
