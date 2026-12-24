package com.thenathe.litelights.render.hdr;

import com.thenathe.litelights.LiteLightsClient;
import net.minecraft.util.Util;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;

/**
 * What the screen the window is on can do, as SDL tells it.
 *
 * @param hdr       whether the screen is in HDR right now
 * @param headroom  how many times brighter than white it gets; 1 when that isn't known
 * @param whiteNits how bright white has to be in the signal for menus to look as they do without HDR
 */
record DisplayLight(boolean hdr, float headroom, float whiteNits) {
    static final DisplayLight STANDARD = new DisplayLight(false, 1.0f, HdrLevels.REFERENCE_WHITE);
    /**
     * For tests: takes the screen for an HDR one that gets to 1,000 nits, whatever SDL says. A surface without an
     * HDR10 format still can't show HDR.
     */
    private static final boolean ASSUMED = Boolean.getBoolean("litelights.hdr.assumeDisplay");
    /** Windows gives its SDR white as a multiple of this. */
    private static final float WINDOWS_WHITE_UNIT = 80.0f;

    static DisplayLight of(long window) {
        if (ASSUMED) {
            return new DisplayLight(true, HdrLevels.USUAL_PEAK / HdrLevels.REFERENCE_WHITE, HdrLevels.REFERENCE_WHITE);
        }
        try {
            int properties = SDLVideo.SDL_GetWindowProperties(window);
            if (properties == 0 || !SDLProperties.SDL_GetBooleanProperty(properties, SDLVideo.SDL_PROP_WINDOW_HDR_ENABLED_BOOLEAN, false)) {
                return STANDARD;
            }
            float headroom = SDLProperties.SDL_GetFloatProperty(properties, SDLVideo.SDL_PROP_WINDOW_HDR_HEADROOM_FLOAT, 1.0f);
            float white = HdrLevels.REFERENCE_WHITE;
            if (Util.getPlatform() == Util.OS.WINDOWS) {
                // Wayland compositors move the signal's reference white to the desktop's brightness; Windows shows it as sent.
                white = WINDOWS_WHITE_UNIT * SDLProperties.SDL_GetFloatProperty(properties, SDLVideo.SDL_PROP_WINDOW_SDR_WHITE_LEVEL_FLOAT,
                    HdrLevels.REFERENCE_WHITE / WINDOWS_WHITE_UNIT);
            }
            return new DisplayLight(true, Math.max(headroom, 1.0f), white);
        } catch (RuntimeException | LinkageError failure) {
            LiteLightsClient.LOG.warn("Couldn't ask whether the screen is in HDR", failure);
            return STANDARD;
        }
    }
}
