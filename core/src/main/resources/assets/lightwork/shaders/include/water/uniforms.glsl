#ifndef LIGHTWORK_WATER_UNIFORMS_GLSL
#define LIGHTWORK_WATER_UNIFORMS_GLSL

// The water stream's own uniforms. Written once per frame by
// com.thenathe.lightwork.render.feature.water.WaterUniforms; the field order there must match this block.
layout(std140) uniform LightworkWater {
    vec4 LightworkWaterSkyColor;       // rgb sky colour overhead, a = 1 when the dimension has a sky
    vec4 LightworkWaterHorizonColor;   // rgb fog colour at the horizon
    vec4 LightworkWaterStillSprite;    // block atlas rectangles (u0, v0, u1, v1) of the four fluid sprites
    vec4 LightworkWaterFlowSprite;
    vec4 LightworkLavaStillSprite;
    vec4 LightworkLavaFlowSprite;
    vec4 LightworkFluidStripLayout;    // large textures in LightworkFluidData: x still frame width, y flow frame width
                                  // (texture u), z still frame height, w flow frame height (texture v)
    vec4 LightworkWaterFrames;         // x still frame, y flow frame (fraction = blend toward the next frame),
                                  // z still frame count, w flow frame count
    vec4 LightworkLavaFrames;          // the same for lava
    vec4 LightworkWaterParams;         // x reflection strength, y unused, z water tile blocks, w lava tile blocks
    vec4 LightworkWaterDepth;          // device depth = x + y / view depth; z texels to a block of the lava; w unused
    ivec4 LightworkWaterFlags;         // x LIGHTWORK_WATER_* bits, y/z column map origin (block x, z), w level min y
    ivec4 LightworkWaterTileOrigin;    // camera block modulo the still (xy) and flowing (zw) water tile
    ivec4 LightworkLavaTileOrigin;     // the same for lava
    ivec4 LightworkWaterAnchor;        // xy camera block modulo 2048, for procedural patterns
    vec4 LightworkWaterOverlaySprite;  // the water overlay sprite (sides beside glass and leaves)
    vec4 LightworkIceSprites[3];       // ice, packed ice and blue ice
    vec4 LightworkFluidStripColumns;   // texture u where each column of frames starts: water still, water flow,
                                  // lava still, lava flow
    vec4 LightworkAlternateFluidSprites[4]; // the same fluid sprites from another mod's namespace (water still,
                                       // water flow, lava still, lava flow), or off the atlas when none
    vec4 LightworkWaterSpriteMeans[7];      // rgb average colour of: water still, flow, overlay, the other
                                       // namespace's still and flow, the large still and flow textures
    vec4 LightworkWaveTrains[4];       // ocean waves out at sea: xy wave vector (radians per block), z phase now,
                                  // w share of the swell (0 = unused); see OceanSwell
    vec4 LightworkWaveInfo;            // x sea state 0 (calm) to 1 (storm), y the shore waves' phase now (whole waves
                                  // counted up to 1024), z their wave number (radians per block), w Shore
                                  // run-up (1 to 2: how far the swash runs in fair weather; 1 = default)
    vec4 LightworkWaveWind;            // xy how far the wind has carried the gusts, in blocks (0 to 6400); z Wave
                                  // foam (0.25 to 2: the surf's and the swash's foam lines thinner or
                                  // thicker; 1 = default); w the biome's water tint, packed 0xRRGGBB
    vec4 LightworkGlassSprites[3];          // block atlas rectangles of snow, sand and red sand (weather on
                                       // glass draws in them), or off the atlas while unknown
    ivec4 LightworkWakeWindow;         // wakes: xy the field's first cell less the camera block's (4 cells a block);
                                  // z, w unused
    vec4 LightworkWakeParams;          // wakes: x 1 to draw their foam, y the partial tick; z, w unused
    ivec4 LightworkFluidExtent;        // what the column map's texels hold: x the highest fluid surface, in their height
                                  // steps (0 = no fluid; FluidColumnMap.highestSurface); y 1 while a plant stands
                                  // in snow in the snow cover region (anyPlantInSnow); z, w the bits of the 8 x 8
                                  // atlas cells the fluid and ice sprites reach (FluidSpriteCells), low half in z
    // The Screen-space and Ray Traced reflections (render.feature.reflections.Reflections; include/reflections/).
    ivec4 LightworkReflectionFlags;    // x LIGHTWORK_REFLECT_* bits, y how many steps a ray over the screen may take, z the
                                  // width of a tile in pixels (0 = no picture of the scene), w unused
    vec4 LightworkReflectionClouds;    // the Layered clouds in the sky map: x their height over the camera, y their opacity
                                  // (0 = none); z, w unused
    vec4 LightworkReflectionCloudColour; // rgb their colour for the time of day; w unused
    uvec4 LightworkTracedReflections;  // xy the address of what the rays need (lightwork:traced_reflections.glsl), 0 = no
                                  // rays; zw unused
};

// LightworkReflectionFlags.x
const int LIGHTWORK_REFLECT_ON_SMOOTH = 1; // puddles, glass and smooth blocks, not only water and ice

// LightworkWaterFlags.x
const int LIGHTWORK_WATER_REALISTIC = 1;
const int LIGHTWORK_WATER_BIOME_DEPTH = 2;
const int LIGHTWORK_WATER_REFLECTIONS = 4;
const int LIGHTWORK_WATER_ICE_REFLECTIONS = 8;
const int LIGHTWORK_WATER_SHORE_FOAM = 16;
const int LIGHTWORK_WATER_LAVA_CRUST = 32;
const int LIGHTWORK_WATER_FLOATING_LEAVES = 64;
const int LIGHTWORK_WATER_CAUSTICS = 128;
const int LIGHTWORK_WATER_LARGE_WATER = 256;
const int LIGHTWORK_WATER_LARGE_LAVA = 512;
const int LIGHTWORK_WATER_FALLING_WATER = 1024;
const int LIGHTWORK_WATER_COLUMN_MAP = 2048;
const int LIGHTWORK_WATER_ENHANCED = 4096;
const int LIGHTWORK_WATER_VANILLA_SPRITES = 8192;
const int LIGHTWORK_WATER_DRIFTING_FOAM = 16384;
const int LIGHTWORK_WATER_OCEAN_WAVES = 32768;
const int LIGHTWORK_WATER_WAKES = 65536;
const int LIGHTWORK_WATER_GROUND_LEAVES = 131072; // Leaves under trees (vegetation/ground_leaves.glsl)
const int LIGHTWORK_WATER_SNOW_COVER = 262144;    // Snowy leaves and ground (weather/snow_cover.glsl)
const int LIGHTWORK_WATER_SHORE_FILM_FOAM = 524288;       // Shore water: foam on the swash's run-up (waves.glsl)
const int LIGHTWORK_WATER_SHORE_FILM_FOAM_BACK = 1048576; // and on its way back too

// Two samplers of its own, everything else packed into them (docs/ARCHITECTURE.md, "Texture units").
//
// The opaque scene, copied just before translucent terrain is drawn: rgb its colour, a its view
// depth in blocks (65000 for the sky). While no copy is valid (the solid pass, frames without water)
// a 1x1 placeholder is bound instead.
#ifdef LIGHTWORK_REFLECTS_LAST_FRAME
// Solid surfaces are drawn before the copy is taken. In reflections (ReflectionVariants) they see the last frame's.
uniform sampler2D LightworkLastScene;
#define LightworkScene LightworkLastScene
#else
uniform sampler2D LightworkScene;
#endif
#ifdef LIGHTWORK_REFLECTIONS
// The sky and the depth of the screen in tiles, see reflections/layout.glsl.
uniform sampler2D LightworkReflections;
#endif
// The column map in the corner (one texel per block column around the camera, see FluidColumnGrid:
// surface height, shore and leaf data), under it the rain tops (RainTopGrid) with the surface flow in
// their blue and alpha (FluidFlowGrid), under those the shore field for the ocean waves (ShoreField)
// and the wakes (WakeField), where leaves lie under trees (GroundLeavesGrid), where snow gathers on
// leaves and under trees (SnowCoverGrid) and the lava surfaces (LavaSurfaceGrid), and once loaded the
// large water and lava textures beside them.
uniform sampler2D LightworkFluidData;
// The block atlas, to split a shaded fluid colour back into its texture and the rest. Shaders that
// sample the atlas themselves (terrain, block models, Sodium) name their own sampler in
// LIGHTWORK_HOST_BLOCK_ATLAS before the hooks, so this costs them no texture unit; the same texture
// and the same filtering the fluid was drawn with.
#ifdef LIGHTWORK_HOST_BLOCK_ATLAS
    #define LightworkWaterAtlas LIGHTWORK_HOST_BLOCK_ATLAS
#else
uniform sampler2D LightworkWaterAtlas;
#endif

bool lightwork_water(int bit) {
    return (LightworkWaterFlags.x & bit) != 0;
}

bool lightwork_in_sprite(vec2 uv, vec4 rect) {
    return all(greaterThanEqual(uv, rect.xy)) && all(lessThan(uv, rect.zw));
}

// Water and lava are recognised by their sprites rather than the material texture: the fluid
// sprites' rectangles are known exactly, and nothing else uses them.
bool lightwork_is_water_sprite(vec2 uv) {
    return lightwork_in_sprite(uv, LightworkWaterStillSprite) || lightwork_in_sprite(uv, LightworkWaterFlowSprite) || lightwork_in_sprite(uv, LightworkWaterOverlaySprite)
        || lightwork_in_sprite(uv, LightworkAlternateFluidSprites[0]) || lightwork_in_sprite(uv, LightworkAlternateFluidSprites[1]);
}

bool lightwork_is_lava_sprite(vec2 uv) {
    return lightwork_in_sprite(uv, LightworkLavaStillSprite) || lightwork_in_sprite(uv, LightworkLavaFlowSprite)
        || lightwork_in_sprite(uv, LightworkAlternateFluidSprites[2]) || lightwork_in_sprite(uv, LightworkAlternateFluidSprites[3]);
}

// False where no fluid or ice sprite reaches the texel's cell of an 8 x 8 grid over the atlas: one
// bit test that spares most terrain the dozen sprite rectangles below.
bool lightwork_maybe_fluid_sprite(vec2 uv) {
    ivec2 cell = clamp(ivec2(uv * 8.0), ivec2(0), ivec2(7));
    int bit = cell.y * 8 + cell.x;
    int word = bit < 32 ? LightworkFluidExtent.z : LightworkFluidExtent.w;
    return ((word >> (bit & 31)) & 1) != 0;
}

bool lightwork_is_ice_sprite(vec2 uv) {
    return lightwork_in_sprite(uv, LightworkIceSprites[0]) || lightwork_in_sprite(uv, LightworkIceSprites[1]) || lightwork_in_sprite(uv, LightworkIceSprites[2]);
}

#endif
