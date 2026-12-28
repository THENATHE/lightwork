package com.thenathe.vibrancyvulkanized;

import com.thenathe.vibrancyvulkanized.config.VibrancyOptions;
import com.thenathe.vibrancyvulkanized.resources.ShadowGroup;
import java.util.EnumMap;
import java.util.Map;

/**
 * The current value of everything that can be tuned. All of it is read every frame and can be changed at any time. The
 * values here are the defaults, the config file and screen know the ones listed in {@link VibrancyOptions}.
 */
public final class VibrancySettings {
    public static final int AUTOMATIC = 0;

    /** Off means that the game looks as if the mod weren't there. */
    public static boolean enabled = true;
    /** Whether lights shine on water, glass and other translucent surfaces. */
    public static boolean translucentLightEnabled = true;

    /** Entity models are lit the same from every side, which leaves shading to the lights. */
    public static boolean removeFaceShading = true;
    /** Takes the game's even End flash out of the lightmap while sky light draws one with shadows. */
    public static boolean hideEndFlash = true;
    /** What happens to the light the game itself puts on terrain. Only ever a matter of looks. */
    public static VanillaLightMode vanillaLight = VanillaLightMode.UNCHANGED;

    /** Light that bounces off surfaces. {@link GlobalIllumination#RAY_TRACED} is only a wish, like {@link #hardwareRayTracing}. */
    public static GlobalIllumination globalIllumination = GlobalIllumination.OFF;
    public static float globalIlluminationStrength = 1.0F;
    /** How many rays look for bounced light, for both kinds of it. 1 stands for a number that suits each. */
    public static float bounceRays = 1.0F;
    /** How many times light is reflected, or {@link #AUTOMATIC} for a number that suits each kind. */
    public static int bounces = AUTOMATIC;

    /** Reflections of lights and the sky on terrain, by how rough each block is and how shallow it is looked at. */
    public static boolean fauxPbrEnabled = false;
    public static float fauxPbrStrength = 1.0F;
    /** Light that comes from the side shows the relief of terrain's textures. */
    public static boolean rakingLightEnabled = false;
    /** Also how high bumps are. */
    public static float rakingLightStrength = 1.0F;
    /** How much bumps follow the shapes a texture shows, joints and stones, rather than every single texel. */
    public static float rakingLightSoftness = 1.0F;

    /** Bumps that light falls on, or real depth that can be looked into. */
    public static SurfaceDepth surfaceDepth = SurfaceDepth.OFF;
    /** How deep textures with depth are, 1 for a sixteenth of a block. */
    public static float surfaceDepthStrength = 1.0F;
    /** How far from the camera, in blocks, textures have depth. It fades out over the last third. */
    public static int surfaceDepthDistance = 22;
    /** Whether the parts of a texture that stick out keep light from the rest. */
    public static boolean surfaceDepthShadows = true;
    public static boolean surfaceDepthEdges = false;

    /** How much of its relief each kind of material has, and how rough it is, both of what is usual for it. */
    public static final Map<SurfaceKind, Float> reliefOfKind = usualForAll();
    public static final Map<SurfaceKind, Float> roughnessOfKind = usualForAll();

    /** Which of the lights that have a row for it cast shadows. */
    public static final Map<ShadowGroup, Boolean> castingGroups = ShadowGroup.defaults();

    public static boolean raytracedLightsEnabled = true;
    /** The nearest lights on screen are drawn, up to this many. */
    public static int maxRaytracedLights = 400;
    public static float raytracedLightBrightness = 1.0F;
    /**
     * Leaves out lamps with no way to the camera, and sunlight where the sky can't be seen. Always on for players, whose
     * row "Skip hidden light" is gone; tests switch it off to compare.
     */
    public static boolean skipHiddenLight = true;
    /** Shadow maps redrawn per frame because blocks changed or a light is new. */
    public static int shadowMapUpdatesPerFrame = 8;
    /** Shadow maps redrawn per frame because of animated textures such as water. Each light is redrawn at most once per tick. */
    public static int animatedShadowMapUpdatesPerFrame = 8;
    /** Highlights of block lights on blocks and items that have a material texture. */
    public static boolean specularEnabled = true;
    public static float specularStrength = 1.0F;
    /** Higher values make highlights smaller and sharper. */
    public static float specularExponent = 1.0F;
    public static float flickerStrength = 1.0F;

    /** Whether the lights of LambDynamicLights, such as a torch in a hand, cast shadows. Off where that mod isn't installed. */
    public static boolean dynamicLightShadows = true;
    /** Leaves the player's own body out of the shadows of the light it holds. */
    public static boolean hideOwnShadow = true;
    /** Whether those lights are drawn here as lamps that move, once that mod draws none itself. */
    public static boolean drawHeldLights;

    public static boolean entityShadowsEnabled = true;
    public static boolean blockEntityShadowsEnabled = true;
    /** How far from the camera, in blocks, block lights cast entity shadows. */
    public static int entityShadowDistance = 32;
    public static int maxEntityShadowLights = 24;
    /** Leaves out the game's round shadows under entities that have real ones. */
    public static boolean hideVanillaEntityShadows = true;

    public static boolean subtleLightsEnabled = true;
    public static float subtleLightBrightness = 1.0F;

    public static boolean skyLightEnabled = true;
    public static float skyLightBrightness = 1.0F;
    /** Width of the terrain shadow map. The tint and entity maps are half as wide. */
    public static int skyLightResolution = 4096;
    public static boolean skyLightTranslucentEnabled = true;
    /** How far from the camera, in blocks, entities cast sky light shadows. */
    public static int skyLightEntityShadowDistance = 64;
    /** Whether sky light also shines on entities, not only on terrain. */
    public static boolean skyLightOnEntities = true;

    /**
     * Only a wish, the device may not be able to. What it needs from the graphics driver is only asked for if this is on
     * when the game starts.
     */
    public static boolean hardwareRayTracing = false;
    /** The nearest lights are ray traced, on screen or not, up to this many. All others use their shadow maps. */
    public static int maxRayTracedLights = 32;
    /** How far from the camera, in blocks, lights are ray traced. */
    public static int rayTracedLightDistance = 48;
    /** Only sends rays where a light's shadow map leaves open whether a point is lit. */
    public static boolean raysOnlyAtShadowEdges = true;
    /** The same for the sun and moon, whose map is LiteLights'. */
    public static boolean sunRaysOnlyAtShadowEdges = false;
    /** Rays to the sun and moon as far as shadows reach, and for every lamp, without any shadow maps beside them. */
    public static boolean sunTracedEverywhere = false;
    /** Grid rays find every shadow, and hardware rays are left to whatever else asks for them. */
    public static boolean gridRaysOnly = false;
    /** Only a wish as well. The shadows of mobs, and of everything else that isn't terrain, from block lights. */
    public static EntityShadowMethod entityShadowMethod = EntityShadowMethod.SHADOW_MAPS;
    /** 1 gives shadows sharp edges unless they are {@link #smoothRays smoothed}, more make them as soft as {@link #shadowLightSize} says. */
    public static int raysPerShadow = 1;
    /** Whether neighbouring pixels share the rays they send to a lamp. */
    public static boolean smoothRays = true;
    /** Radius of a lamp in blocks. */
    public static float shadowLightSize = 0.15F;

    // Shared with the shadows of the rest of the mod. Nothing here reads these yet.
    /** How dark shadows are, from 0 to 1. */
    public static float shadowDarkness = 1.0F;
    /** How much darker than the game's own light shadows get. */
    public static float extraShadowDarkness = 0.0F;
    /** How far from the camera, in blocks, sky light casts shadows. */
    public static int skyLightShadowDistance = 192;
    /** How much of the sky's colours sky light has. */
    public static float skyLightColour = 1.0F;
    /** The two halves of {@link #entityShadowsEnabled}, which is on if either is. */
    public static boolean entityShadowsInSkyLight = true;
    public static boolean entityShadowsInBlockLight = true;

    private VibrancySettings() {
    }

    private static Map<SurfaceKind, Float> usualForAll() {
        var usual = new EnumMap<SurfaceKind, Float>(SurfaceKind.class);
        SurfaceKind.WITH_SLIDER.forEach(kind -> usual.put(kind, 1.0F));
        return usual;
    }
}
