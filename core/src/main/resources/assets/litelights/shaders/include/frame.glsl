#ifndef LITELIGHTS_FRAME_GLSL
#define LITELIGHTS_FRAME_GLSL

// Per-frame values shared by every LiteLights shader. Written once per frame by
// com.thenathe.litelights.render.frame.FrameUniforms; the field order there must match this block.
//
// "Camera-relative" positions are world positions minus the camera position, which is what
// vanilla's and Sodium's vertex shaders already compute before the view rotation.
layout(std140) uniform LiteFrame {
    mat4 LiteSunShadowMatrix;        // camera-relative position -> sun shadow clip space (current map)
    mat4 LiteSunShadowMatrixPrev;    // the same for the map being faded out after a swap, or for the other of the two maps that the light is in between of
    mat4 LiteMobShadowMatrix;        // camera-relative position -> mob shadow clip space
    mat4 LiteViewProjection;         // camera-relative position -> clip space, this frame (unjittered)
    mat4 LiteViewProjectionPrev;     // last frame's, rebased onto this frame's camera (for reprojection)
    mat4 LiteInverseViewProjection;  // clip space -> camera-relative position, this frame
    vec4 LiteSunDirection;           // xyz unit vector toward the sun, w = sin(sun elevation)
    vec4 LiteMoonDirection;          // xyz unit vector toward the moon, w = sin(moon elevation)
    vec4 LiteShadowLightDirection;   // xyz toward the body casting shadows, w = 0 sun, 1 moon
    vec4 LiteSunColor;               // rgb direct light colour (vibrancy applied), a = daylight 0..1
    vec4 LiteAmbientColor;           // rgb tint of sky light in shadow, a = night factor 0..1
    ivec4 LiteCameraBlock;           // camera block position, w = dimension kind (see LITE_DIMENSION_*)
    vec4 LiteCameraFraction;         // camera position minus LiteCameraBlock; w unused
    vec4 LiteTime;                   // x day fraction 0..1, y seconds wrapped at 3600, z the falling-star or meteor-shower preview's elevation in radians (0 = no preview), w its bearing (radians from north, turning east)
    vec4 LiteWeather;                // x rain 0..1, y thunder 0..1, z how much of it falls on the land around the camera, as rain or snow (0 in a desert); w how far over the camera the clouds begin, in blocks (out of reach without any)
    // Lightning (storm099, render.feature.lightning.CloudLightning; see include/skyfog/lightning.glsl).
    // [0] xyz unit vector toward the flashes lighting the air, w how much they light it (0 with Hide Lightning Flashes);
    // [1], [2] the two flashes shown in the clouds: xyz camera-relative centre at the cloud base, w strength;
    // [3] x, y their radii in blocks, z how much the flashes light the land, w how much they light the sky
    vec4 LiteLightning[4];
    vec4 LiteShadowParams;           // x darkness, y sky light a full shadow takes (ShadowDepth), z sunlight colour, w reach in blocks
    vec4 LiteShadowMapInfo;          // x sun map size, y blocks per sun texel, z mob map size, w blocks per mob texel
    vec4 LiteShadowFade;             // x weight of the current sun map (1 = no fade), y light strength 0..1, z unused, w shadow offset in texels
    vec4 LiteScreen;                 // xy framebuffer size, zw reciprocal
    ivec4 LiteFlags;                 // x LITE_FEATURE_* bits, y LITE_LOCK_* bits, z LITE_PASS_*, w material grid shift
    vec4 LiteFeatureValuesA;         // sky-fog: x, y vanilla's sky occluder's start and end angles in degrees (it fades the sky into the fog colour from x to y), z 1 while the sky picture (Improved Fog) is drawn, w unused
    vec4 LiteFeatureValuesB;         // xyz the Mist field's noise drift in blocks, wrapped at 2048 (particles-weather, fog097, include/particle/haze.glsl); w how little of its texture land has to show to be shaded coarsely (shading_rate.glsl), 0 = none
    vec4 LiteFeatureValuesC;         // light-post: x water glint softness and intensity (packed), y glint switches with the ground's softness and intensity above them, z night tone strength, w ray landing strength
    vec4 LiteFeatureValuesD;         // x texels to a block of the water (pixel_lock.glsl); y wind heading in radians (particles-weather); z sway switches, w sway amplitude (vegetation)
    // Sky and fog (sky-fog stream, render.feature.skyfog). Positions and heights are in blocks.
    vec4 LiteHazeColor;              // rgb haze colour lit for the time of day, a = haze density per block at its base height
    vec4 LiteHazeShape;              // x haze height falloff per block, y camera height above the haze base, z ground mist amount, w camera height above the ground
    vec4 LiteFogRange;               // x, y render-distance fog start and end (cylindrical), z camera sky exposure 0..1, w ground mist colour lift
    vec4 LiteSunGlow;                // rgb glow colour around the sun in the haze, a = how tightly it gathers (phase exponent)
    vec4 LiteStormFog;               // rgb storm fog colour, a = storm fog density per block
    vec4 LiteSkyZenith;              // rgb realistic sky colour overhead, a = star brightness 0..1
    vec4 LiteSkyInfo;                // x moon phase 0..7, y night number (for shooting-star nights), z star rotation in radians, w storm cover of the sky 0..1
    vec4 LiteEndTint;                // rgb End colour tint (1 = none), a = End sky aura strength
    vec4 LiteVanillaFog;             // vanilla's fog as the game set it this frame: x, y environmental start and end (spherical), z, w render-distance start and end (cylindrical)
    // Weather on glass (particles-weather, render.feature.weather.GlassWeather; see include/glass/weather.glsl).
    vec4 LiteGlassCold;              // x frost 0..1, y snow 0..1, z dust 0..1, w 1 for red sand
    vec4 LiteGlassInfo;              // x texels per block (0 = nothing to draw); y, z, w unused
    // Puddles (rain099, render.feature.weather.Puddles; see include/weather/puddles.glsl).
    vec4 LitePuddles;                // x how far the puddles have grown, 0 (none) to 1.3 (a long thunderstorm); y rain falling on them 0..1; z the biome's water tint packed 0xRRGGBB; w 1 while previewed rain falls on any land
    // Snowy leaves and ground (snowleaves099, render.feature.weather.SnowyLeaves; see include/weather/snow_cover.glsl).
    vec4 LiteSnowCover;              // x how much snow has gathered, 0 (none) to 1; y 1 while the settings screen previews snow, which shows on canopies in any biome; z 1 while plants standing in snow are whitened; w unused
    // Swinging lanterns, chains and hanging signs (lanterns099, render.feature.vegetation.SwingingLanterns;
    // see include/vegetation/hanging.glsl).
    vec4 LiteSwing;                  // x wind strength 0 (calm) to 1 (strongest storm), y amplitude scale (1; QA raises it), z columns listed, w unused
    ivec4 LiteSwingCells[8];         // a bit per block column where one may swing: row z & 31 (four rows an ivec4), bit x & 31
    ivec4 LiteSwingColumns[64];      // x, y the column's block x and z; z its bottom in 16ths << 12 | swings per hour; w its pivot in 16ths << 5 | mode (0 free, 1 + sign rotation)
    // The rocks ores are drawn on, as the textures in use show them (render.material.OreRocks): for
    // rock i, [2i] its mean colour with the luma taken out (rgb) and how far its texels stray from
    // that (a), [2i + 1] its texels' lowest and highest luma (xy); z, w unused. Glint on ores.
    vec4 LiteOreRocks[6];
    // The render scale (render.feature.upscale.WorldScale).
    vec4 LiteUpscale;                // x the texture LOD bias for the world's own textures (negative: sharper; 0 without FSR 3), y how much brighter HDR draws glowing texels (0 without HDR), z one step of the 8-bit picture (0 with Smooth gradients off or half floats; smooth_gradients.glsl), w how large the sun and moon are drawn (1 as vanilla)
    // The sun or moon of the lighting modes that add its light to the game's (api.SunShadows; see lighting.glsl).
    vec4 LiteAddedSun;               // rgb the light added to what the sun reaches, w 0 = none, 1, and 1 more if not on mobs and 2 more if not on glass and water
    uvec4 LiteTracedSun;             // xy the address of what rays to the sun need (vibrancy:traced_sun.glsl), 0 = no rays; zw the address of the block grid (grid_rays.glsl), 0 = none
    // What far water reflects with Shiny surfaces at Full (api.SkyReflections; see farterrain/far_shine.glsl):
    // [0] rgb the sky above, w how strongly (0 = nothing); [1] rgb the sky at the horizon; [2] rgb sunrise
    // and sunset, w how much of it there is; [3] rgb the light of the sun or moon. w unused in [1] and [3].
    vec4 LiteShine[4];
    // Where light rays land (light_post/surface_light.glsl): how far the two steps across the light, to
    // the side and up, move a point in the kept sun map's clip space (xyz); w unused.
    vec4 LiteRayLanding[2];
    // The block grid that rays are stepped through (render.gridrays.BlockGrid; see grid_rays.glsl). All 0 without one.
    ivec4 LiteGridLow;               // xyz the first block the grid has, relative to the camera's block; w how many bits of a column's x and z its table goes by, and above the lowest 8 bits how many sections a column has
    ivec4 LiteGridHigh;              // xyz one past the grid's last block, the same way; w the y of a column's lowest section
    uvec4 LiteGridTable;             // xy the address of the table of sections; z how many groups of boxes of mobs there are; w which lights these are in the way of
    vec4 LiteGridFootprint[2];       // where a place is in the picture of those boxes as the sun or moon sees them: its dot product with xyz, plus w, for the column and for the row
    // With anti-aliasing on TAA or with FSR 3 the level is drawn a part of a pixel aside, another in every frame, and
    // the matrices above don't know of it: what LiteViewProjection has at uv is found in the level's depth at uv + xy.
    vec4 LiteJitter;                 // xy how far aside this frame's level is drawn, in parts of the screen (0 if it isn't); zw the same for the frame before
};

// LiteFlags.x
// In bit order, with their owner; free: 31. Mirrored in FrameFlags.
const int LITE_FEATURE_SHADOWS = 1;                // core-render
const int LITE_FEATURE_ENHANCED_LIGHT = 2;         // light-post (set by core-render)
const int LITE_FEATURE_MOB_SHADOWS = 4;            // core-render
const int LITE_FEATURE_FAR_TERRAIN = 8;            // the far terrain module: its land is drawn this frame
const int LITE_FEATURE_CAMERA_UNDERWATER = 16;     // core-render
const int LITE_FEATURE_MATERIALS = 32;             // core-render
const int LITE_FEATURE_SUN_MAP = 64;               // core-render
const int LITE_FEATURE_MOB_MAP = 128;              // core-render
const int LITE_FEATURE_SUN_MAP_FADING = 256;       // core-render
const int LITE_FEATURE_ENHANCED_SHADOWS = 512;     // core-render
const int LITE_FEATURE_IMPROVED_TRANSPARENCY = 1 << 10; // core-render: the game's Improved Transparency is on
const int LITE_FEATURE_METEOR_SHOWER = 1 << 11;    // sky-fog: tonight is a meteor shower night (or its preview)
const int LITE_FEATURE_VERTEX_WISPS = 1 << 12;     // sky-fog: Mist wisp detail Per vertex, the terrain's wisps from its vertices
const int LITE_FEATURE_FAR_LAND_CRISP = 1 << 13;   // the far terrain module: far land drawn with Fade into the fog off ends crisp against the sky
const int LITE_FEATURE_STORM_FOG = 1 << 14;        // sky-fog
const int LITE_FEATURE_SKY_OCCLUDER = 1 << 15;     // sky-fog: vanilla's sky occluder fades the sky into the fog colour (its angles in LiteFeatureValuesA.xy)
const int LITE_FEATURE_SHOOTING_STARS = 1 << 16;   // sky-fog
const int LITE_FEATURE_REALISTIC_SKY = 1 << 17;    // sky-fog
const int LITE_FEATURE_LITE_CLOUDS = 1 << 18;      // sky-fog
const int LITE_FEATURE_LITE_SKY = 1 << 19;         // sky-fog: LiteLights draws the sun, moon and stars
const int LITE_FEATURE_DEBUG_SHADOWS = 1 << 20;    // core-render: -Dlitelights.debug=shadows shows the shadow lookup
const int LITE_FEATURE_LITE_FOG = 1 << 21;         // sky-fog: lite_fog replaces vanilla's fog (Atmospheric or Off)
const int LITE_FEATURE_HAZE = 1 << 22;             // sky-fog: atmospheric haze (Atmospheric); off means fog Off
const int LITE_FEATURE_GROUND_MIST = 1 << 23;      // sky-fog
const int LITE_FEATURE_BLOOM_MASK = 1 << 24;       // light-post: write the emissive mask into alpha for bloom
const int LITE_FEATURE_NIGHT_TONE = 1 << 25;       // light-post: cool moonlit sky light at night
const int LITE_FEATURE_TERRAIN_GLINT = 1 << 26;    // light-post: at least one glint row is on; LiteFeatureValuesC.y has which
const int LITE_FEATURE_UNDERWATER_GLINT = 1 << 27; // light-post: glint while the camera is under water
const int LITE_FEATURE_RAY_LANDING = 1 << 28;      // light-post: light rays brighten the surfaces they land on
const int LITE_FEATURE_SKYLESS = 1 << 29;          // sky-fog: no sky light (Nether, End, cave dimensions)
const int LITE_FEATURE_END_TINT = 1 << 30;         // sky-fog

// LiteFlags.y
const int LITE_LOCK_SHADOWS = 1;
const int LITE_LOCK_LIGHT_RAYS = 16;
// Beside the locks: the sun's shadows of the last frame are there to be read in place of a ray (shadow_mask.glsl).
const int LITE_REUSED_SHADOWS = 4;
// Hardware rays had their say in that picture where a mob was in the way, so it answers there as well.
const int LITE_REUSED_MOB_SHADOWS = 8;
// The picture is drawn in half floats (HDR, Soft highlights): light above white keeps its colour and isn't cut off.
const int LITE_LIGHT_ABOVE_WHITE = 32;
// For measuring where the time of grid rays goes (-Dlitelights.gridrays.test): every ray answers that its light is
// seen without taking a step, or every block that isn't empty is a whole cube.
const int LITE_TEST_NO_RAYS = 64;
const int LITE_TEST_CUBES = 128;

// LiteFlags.z: 1 in a world pass, 2 for the first-person hand, 0 (neutral) anywhere else. Anything
// that is not a world pass must look exactly like vanilla (GUI items, the hand, map previews).
const int LITE_PASS_WORLD = 1;
const int LITE_PASS_HAND = 2;

// LiteCameraBlock.w
const int LITE_DIMENSION_OVERWORLD = 0;
const int LITE_DIMENSION_NETHER = 1;
const int LITE_DIMENSION_END = 2;
const int LITE_DIMENSION_MODDED = 3;

bool lite_feature(int bit) {
    return (LiteFlags.x & bit) != 0;
}

bool lite_locked(int bit) {
    return (LiteFlags.y & bit) != 0;
}

bool lite_world_pass() {
    return LiteFlags.z == LITE_PASS_WORLD;
}

// The LOD bias to read the world's textures with: AMD's for FSR 3 at the render scale, else 0. The
// neutral and hand copies of the block carry 0.
float lite_mip_bias() {
    return LiteUpscale.x;
}

// The same as a factor on texture gradients (textureGrad), 2^bias.
float lite_mip_gradient_scale() {
    return exp2(LiteUpscale.x);
}

// Position relative to the camera's block corner. Unlike a full world position this keeps its
// sub-block precision at any distance from the world origin, so fract() on it is exact.
vec3 lite_block_local(vec3 cameraRelative) {
    return cameraRelative + LiteCameraFraction.xyz;
}

vec3 lite_camera_relative(vec3 blockLocal) {
    return blockLocal - LiteCameraFraction.xyz;
}

// Where the eye is this frame, camera-relative. View bobbing moves it off the camera position by up
// to about a tenth of a block (the level's projection carries the bob's offset), so directions toward
// what is seen start here. It is the point the projection sends to clip w = 0, which the inverse
// matrix's third column holds. The neutral block's matrices are identity: there it is the camera.
vec3 lite_view_origin() {
    vec4 eye = LiteInverseViewProjection[2];
    return abs(eye.w) > 1.0e-6 ? eye.xyz / eye.w : vec3(0.0);
}

#endif
