package com.thenathe.litelights.config;

/**
 * How far the shadows of the sun and moon reach: as many blocks as Shadow distance says, or with Shadows as
 * far as the land as far as the game draws land around the player.
 *
 * <p>Shadows fade out over the last tenth of their reach, where Far shadows take over. With the land's reach
 * that tenth starts where the land ends, so near land has nothing but real shadows.
 */
public final class ShadowReach {
    /** Where shadows start to fade, as a share of their reach. The shaders have the same number (shadow.glsl). */
    private static final float FADE_STARTS_AT = 0.9f;
    /** The game's own longest render distance. Mods that go further have the rest in Far shadows. */
    static final int MOST_CHUNKS = 32;
    /** Land is drawn in whole chunks, so it goes up to one further than the render distance. */
    private static final int LAND_PAST_RENDER_DISTANCE = 16;

    private static volatile int renderDistance = 12;

    private ShadowReach() {
    }

    /**
     * From the renderer: how many chunks around the player are drawn, which a server can have less of than the game is
     * set to. Returns whether that is another number than before.
     */
    public static boolean setRenderDistance(int chunks) {
        int before = renderDistance;
        renderDistance = Math.clamp(chunks, 2, MOST_CHUNKS);
        return renderDistance != before;
    }

    public static boolean followsLand(OptionValues values) {
        return values.on(LiteLightsOptions.SHADOWS_TO_LAND_EDGE);
    }

    /** What the Shadow distance row shows, in blocks. */
    static int shown(OptionValues values) {
        return followsLand(values) ? renderDistance * 16 : values.get(LiteLightsOptions.SHADOW_REACH);
    }

    /** How far there has to be something in the shadow map, or in the scene for rays where these replace it. */
    public static int ofMap(OptionValues values) {
        return followsLand(values) ? landEdge(renderDistance) : chosen(values);
    }

    /** Where shadows have faded out and Far shadows are all there is. */
    public static int fadedOut(OptionValues values) {
        return followsLand(values) ? fadedOutFor(renderDistance) : chosen(values);
    }

    /** A map goes as far as the row says. Rays only find land that is drawn, and Far shadows take over from there. */
    private static int chosen(OptionValues values) {
        int reach = values.get(LiteLightsOptions.SHADOW_REACH);
        return LightingPlan.tracesEverything(values) ? Math.min(reach, renderDistance * 16) : reach;
    }

    static int landEdge(int chunks) {
        return chunks * 16 + LAND_PAST_RENDER_DISTANCE;
    }

    static int fadedOutFor(int chunks) {
        return (int) Math.ceil(landEdge(chunks) / FADE_STARTS_AT);
    }
}
