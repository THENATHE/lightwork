// The light of all lamps that reach a surface, and what their shadows take from the game's own light there. This is the one way
// in which lamps light anything: solid terrain, water and glass, and mobs.
//
// Every lamp gives its own light, colour, flicker and shadow, and all of that is added up. Relief and shine, which would be most
// of the work, are not worked out for each lamp (lamp_sums.glsl): relief is once for each side that light comes from, and shine
// once for the one lamp whose reflection is seen best. So nothing of the surface has to be known while the lamps are added up, and
// it is read afterwards. Where only shadows arrive, as around glowstone, it isn't read at all.
//
// Whether a lamp is seen comes from one of three places:
// - LAMP_ANSWERS: a pass over the screen has sent the rays of all lamps before this is drawn (lamp_rays/answers.fsh), and what
//   it found for the pixel is read. That is how solid terrain and solid mobs are lit nearly always. With LAMP_TINTS there were hardware
//   rays among those, and light that came through stained glass has a colour from it.
// - RAY_QUERY: hardware rays from here, one for each lamp.
// - neither: a ray through the block grid from here, one for each lamp. Water and glass aren't in what the pass goes by.
//
// With SHADES it also takes from the game's light what the shadows of the lamps do, see lamp_shade.glsl. SHADE_ONLY does
// nothing else, for mobs: they are drawn in another way for it than for light.
//
// MOVING is for lamps that move, such as a torch in a hand (MovingLamps). The game's own light has nothing of those, so
// they bring that part of it along, which goes around corners and lights faces that are turned away as well. Only the
// first of them have shadows. The rest shine in the same way, but for the walls that moving_lamps.glsl knows of.
#ifdef SHADE_ONLY
#define SHADES
#endif
#include <sodium:globals.glsl>
#include <lightwork:lamps_together.glsl>
#include <lightwork:lamp_grid.glsl>
#include <lightwork:pixel_alignment.glsl>
#include <lightwork:light_fog.glsl>
#include <lightwork:water_mask.glsl>
#ifdef LAMP_ANSWERS
#include <lightwork:lamp_answers.glsl>
#include <lightwork:shadow_mask.glsl>
#else
#include <lightwork:grid_light.glsl>
#endif
#ifdef RAY_QUERY
#include <lightwork:ray_query_term.glsl>
#endif
#include <lightwork:surface_shading.glsl>
#if defined(RELIEF) && !defined(SHADE_ONLY)
#define LAMP_RELIEF
#endif
#if defined(SURFACE_DEPTH) && defined(LAMP_RELIEF)
#define LAMP_DEPTH
#endif
#if defined(TERRAIN) && (defined(LAMP_ANSWERS) || defined(TRANSLUCENT) && !defined(RAY_QUERY))
#define KEEPS_PLAIN
#endif
// what the loop itself goes by is packed as well while a ray is out
#if !defined(KEEPS_PLAIN) && !defined(LAMP_ANSWERS)
#define KEEPS_NORMAL_PACKED
#endif
#include <lightwork:lamp_sums.glsl>
#ifdef MOVING
#include <lightwork:moving_lamps.glsl>
#endif
#include <lightwork:covered_sprite.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:smooth_gradients.glsl>
#if defined(COARSE) && defined(TERRAIN)
#include <lightwork:corner_shade.glsl>
#include <lightwork:shading_rate_place.glsl>
#endif
#ifdef SHADES
#include <lightwork:lamp_shade.glsl>
#endif
#ifdef LAYERS
#include <lightwork:entity_layers.glsl>
#endif

layout(location = 0) in vec3 v_Position; // relative to u_Origin, where it is without wind
layout(location = 1) in vec3 v_ViewPosition; // relative to the camera
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_Fade;
#if defined(TERRAIN) || defined(SHADE_ONLY)
layout(location = 5) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
#endif

#ifdef COARSE
// "Torch light resolution": this runs once for two by two pixels. TAA and FSR 3 draw the level a part of a pixel aside in every
// frame, and the middle of such a square would be on one side of a texel's edge in one frame and on the other in the next,
// with twice the step that they smooth out. So the surface is looked at where it is without that.
vec2 g_TexCoord;
vec3 g_Position;
vec3 g_ViewPosition;
#ifdef TERRAIN
vec2 g_PixelsMoved;
#endif

// Where the surface is without the jitter, in squares, as the slopes are
vec2 withoutJitter() {
    return LightworkJitter.xy * LightworkScreen.xy * 0.5;
}

void standStill() {
    vec2 aside = withoutJitter();
    g_TexCoord = v_TexCoord + dFdx(v_TexCoord) * aside.x + dFdy(v_TexCoord) * aside.y;
    g_Position = v_Position + dFdx(v_Position) * aside.x + dFdy(v_Position) * aside.y;
    g_ViewPosition = v_ViewPosition + dFdx(v_ViewPosition) * aside.x + dFdy(v_ViewPosition) * aside.y;
}

#ifdef TERRAIN
// The middle of a square can lie past the edge of the face, where the atlas has another texture: thin things such as flower pots
// had dark specks along their edges. The slopes are from one square to the next, taken before anything is moved. Returns the
// colour of the face there, packed, as it isn't needed until the lamps are added up.
uvec2 stayOnFace(vec2 texCoordDx, vec2 texCoordDy, vec3 positionDx, vec3 positionDy, vec3 viewPositionDx, vec3 viewPositionDy) {
    vec2 aside = withoutJitter();
    vec4 share = lightwork_cornerShare + dFdx(lightwork_cornerShare) * aside.x + dFdy(lightwork_cornerShare) * aside.y;
    vec2 back = lightwork_way_onto_face(share);
    g_TexCoord += texCoordDx * back.x + texCoordDy * back.y;
    g_Position += positionDx * back.x + positionDy * back.y;
    g_ViewPosition += viewPositionDx * back.x + viewPositionDy * back.y;
    g_PixelsMoved = back * 2.0;
    aside += back;
    share = lightwork_cornerShare + dFdx(lightwork_cornerShare) * aside.x + dFdy(lightwork_cornerShare) * aside.y;
    vec4 shade = lightwork_cornerShade + dFdx(lightwork_cornerShade) * aside.x + dFdy(lightwork_cornerShade) * aside.y;
    vec4 color = lightwork_ease_corner_shade(v_Color + dFdx(v_Color) * aside.x + dFdy(v_Color) * aside.y, share, shade);
    return uvec2(packHalf2x16(color.rg), packHalf2x16(color.ba));
}
#endif

#define v_TexCoord g_TexCoord
#define v_Position g_Position
#define v_ViewPosition g_ViewPosition
#endif

uniform sampler2D u_BlockTex;
uniform sampler2D u_MaterialTex;
#ifdef LAMP_ANSWERS
uniform usampler2D u_LampAnswers;

// u_Origin.w: how often the size of the pass was halved, 4 more where the pixels of a texel share an answer, and above
// that and the bits of moving_lamps.glsl how many pixels to each side a soft edge looks
const int HALVINGS = 3;
const int TEXELS_SHARE = 4;
const int SOFT_STEP_SHIFT = 18;
#endif

#ifdef TERRAIN
#include <lightwork:terrain_colour.glsl>
#endif

layout(location = 0) out vec4 fragColor;

#ifdef LAMP_ANSWERS
// Whether what the pass found is of the surface that is drawn, by how far away it is and which way it faces. A mob takes
// whatever the pass knows to be a mob, and so does a plant that the wind has moved out of its block.
bool isOfSurface(uvec4 found, float facing, float slack) {
    float foundFacing = float(lampFacingOf(found)) / 8.0;
#ifdef TERRAIN
    bool canBeMob = facing > 0.45;
#else
    const bool canBeMob = true;
#endif
    facing = canBeMob && foundFacing == LAMP_FACING_OF_MOBS ? foundFacing : facing;
    return found.w != 0u && lightwork_mask_same_surface(1.0 / gl_FragCoord.w, facing, uintBitsToFloat(found.z), foundFacing, slack);
}

bool isOfSurface(uvec4 found, float facing) {
    return isOfSurface(found, facing, 1.0);
}

#ifdef LAMP_TINTS
// The colour that glass on the way has left of the light of all lamps at the pixel
uint g_LampTint = LAMP_NO_TINT;

uvec2 answersIn(uvec4 found) {
    g_LampTint = lampTintOf(found);
    return found.xy;
}
#else
#define answersIn(found) ((found).xy)
#endif

// What the lamps' pass found for the pixel. With Torch shadow resolution on Half or Quarter one pixel of the pass
// answers for four or sixteen of the screen. On Quarter that shows at the outline of a thing, where the sixteen are
// not all of one surface: a pixel whose answer is of another surface takes that of the pass's pixel beside it, on the side
// this one lies on, if that one is of its own.
//
// "Misc torch optimizations" keeps the texels of blocks sharp on Half and Quarter (TEXELS_SHARE): every pixel of a
// texel asks the pass's pixel that the middle of the texel is in, toTexel pixels from here, so that all of them get
// the one answer and the edge of a shadow runs along texels and not along the pass's larger pixels. The pass sent
// its ray from the middle of a texel too. Where something else is in front of the middle, the pixel asks as above.
uvec2 lampAnswersHere(vec3 normal, vec2 toTexel) {
    int halvings = int(u_Origin.w) & HALVINGS;
#if defined(COARSE) && defined(TERRAIN)
    vec2 here = gl_FragCoord.xy + g_PixelsMoved;
#else
    vec2 here = gl_FragCoord.xy;
#endif
    ivec2 pixel = ivec2(here);
    ivec2 place = pixel >> halvings;
    ivec2 last = textureSize(u_LampAnswers, 0) - 1;
    float facing = lightwork_mask_facing(normal);
#ifdef TERRAIN
    if (halvings > 0 && (int(u_Origin.w) & TEXELS_SHARE) != 0) {
        ivec2 middle = ivec2(here + clamp(toTexel, -64.0, 64.0)) >> halvings;
        if (middle != place) {
            // half a texel away is within what counts as the same depth
            uvec4 there = texelFetch(u_LampAnswers, clamp(middle, ivec2(0), last), 0);
            if (isOfSurface(there, facing)) {
                return answersIn(there);
            }
        }
    }
#endif
    uvec4 found = texelFetch(u_LampAnswers, place, 0);
#ifdef TERRAIN
    if (halvings < 2) {
        return answersIn(found);
    }
#endif
    if (isOfSurface(found, facing)) {
        return answersIn(found);
    }
    // lit where the pass saw no surface at all, as a place without an answer is
    uvec2 others = found.w != 0u ? found.xy : uvec2(0xFFFFFFFFu);
#ifndef TERRAIN
    const uint OF_MOBS = uint(LAMP_FACING_OF_MOBS * 8.0);
    bool isNearMob = lampFacingOf(found) == OF_MOBS;
    uvec2 ofMobs = isNearMob ? found.xy : uvec2(0xFFFFFFFFu);
#endif
    int across = 1 << halvings;
    ivec2 side = ivec2(greaterThanEqual(pixel & across - 1, ivec2(across >> 1))) * 2 - 1;
    for (int i = 1; i < 4; i++) {
        uvec4 beside = texelFetch(u_LampAnswers, clamp(place + side * ivec2(i & 1, i >> 1), ivec2(0), last), 0);
        if (isOfSurface(beside, facing)) {
            return answersIn(beside);
        }
#ifndef TERRAIN
        // Nothing near may be as far away as the mob is here, as at the narrow side of a leg. A lamp then only shines on it if
        // it does on all of them, those of mobs before others: a bright line along a dark mob is seen, and a dark one is not.
        others &= beside.w != 0u ? beside.xy : uvec2(0xFFFFFFFFu);
        if (lampFacingOf(beside) == OF_MOBS) {
            ofMobs &= beside.xy;
            isNearMob = true;
        }
#endif
    }
#ifndef TERRAIN
    return isNearMob ? ofMobs : others;
#else
    return others;
#endif
}

#ifdef LAMP_SOFT
// "Soften torch shadow edges": how much of every lamp is seen, from the pixel's own answer, which counts twice, and from
// what the pass found four pixels to each side ("Shadow blur reach" says how many), where that is of the same surface.
// The five are read once and added up for all lamps together, as binary numbers of three digits with the digits of a slot
// in three pairs of words.
const int SOFT_WEIGHT_BITS = 3;
const int USUAL_SOFT_STEP = 4;

struct SoftAnswers {
    uvec2 ones;
    uvec2 twos;
    uvec2 fours;
    uint weight; // of those that were added, and above its three bits the colour of the light with LAMP_TINTS
};

SoftAnswers softLampAnswers(uvec2 answers, vec3 normal) {
    int halvings = int(u_Origin.w) & HALVINGS;
    int away = int(u_Origin.w) >> SOFT_STEP_SHIFT;
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(u_LampAnswers, 0) - 1;
    float facing = lightwork_mask_facing(normal);
    float slack = max(1.0, float(away) / float(USUAL_SOFT_STEP));
    SoftAnswers soft = SoftAnswers(uvec2(0u), answers, uvec2(0u), 2u);
    for (int i = 0; i < 4; i++) {
        ivec2 aside = (i < 2 ? ivec2(away, 0) : ivec2(0, away)) * ((i & 1) * 2 - 1);
        uvec4 beside = texelFetch(u_LampAnswers, clamp(pixel + aside >> halvings, ivec2(0), last), 0);
        if (isOfSurface(beside, facing, slack)) {
            uvec2 toTwos = soft.ones & beside.xy;
            soft.ones ^= beside.xy;
            soft.fours |= soft.twos & toTwos;
            soft.twos ^= toTwos;
            soft.weight += 1u;
        }
    }
#ifdef LAMP_TINTS
    soft.weight |= g_LampTint << SOFT_WEIGHT_BITS;
#endif
    return soft;
}

float readSoftAnswer(SoftAnswers soft, int slot) {
    return (readLampAnswer(soft.ones, slot) + 2.0 * readLampAnswer(soft.twos, slot) + 4.0 * readLampAnswer(soft.fours, slot)) / float(soft.weight & (1u << SOFT_WEIGHT_BITS) - 1u);
}
#endif
#endif

// anything less rounds to nothing when it is added to the 8 bit colour of the screen
const float LEAST_VISIBLE = 0.5 / 255.0;

// Added one after the other, each lamp would be rounded by itself, and the faintest ones would never show however many there are.
// With Smooth gradients those are left out as well, but only the sum of the others is rounded.
vec3 asOnScreen(vec3 light) {
#if defined(EIGHT_BITS) && !defined(MOVING)
    if (LightworkUpscale.z > 0.0) {
        return max(light.r, max(light.g, light.b)) < LEAST_VISIBLE ? vec3(0.0) : light;
    }

    return round(light * 255.0) / 255.0;
#else
    return light;
#endif
}

#ifdef TERRAIN
// relative to the camera, and the one position that is kept through the loop over the lamps
#define stillPosition (v_Position + (u_Origin.xyz - u_CameraOffset))
#else
#define stillPosition v_ViewPosition
#endif

// The way from a lamp to the pixel
vec3 fromLamp(vec4 sphere) {
#ifdef TERRAIN
    return stillPosition - (sphere.xyz - u_CameraOffset);
#else
    return v_Position - (sphere.xyz - u_Origin.xyz);
#endif
}

// A lamp as it is seen from the pixel
struct LampFromHere {
    uvec4 light; // see lamp_grid.glsl
    vec3 lightToFrag;
    vec3 position; // the same way to the middle of the texel, barely in front of the surface so that rounding can't put it behind
    float distanceToLight;
    vec3 toLight;
    float diffuse;
    float falloff;
};

LampFromHere lampFromHere(int index, vec4 sphere, vec3 normal, vec3 shift) {
    LampFromHere lamp;
    lamp.light = readLampLight(index);
    lamp.lightToFrag = fromLamp(sphere);
    lamp.position = lamp.lightToFrag + normal * 1e-3 + shift;
    lamp.distanceToLight = length(lamp.position);
    lamp.toLight = -lamp.position / lamp.distanceToLight;
    lamp.diffuse = dot(normal, lamp.toLight);
    lamp.falloff = 1.0 - lamp.distanceToLight / sphere.w;
    return lamp;
}

#ifdef SHADES
// The level of light that the game has at the pixel, from both of its levels
float knownLevel(uint levels) {
    return clamp(unpackHalf2x16(levels).x / 16.0, 0.0, 15.0);
}

// closer to a lamp than this none of its shadows are in the game's own light, in blocks
const float LEAST_WAY = 0.9;

// Right beside a lamp that shares its block with others there can be shade as well, so for those it is less.
float leastWay(LampFromHere lamp) {
    return LEAST_WAY - lampCloserShade(lamp.light);
}

// The game's own light only gets so far from a lamp, and around that a lamp is no more than what it adds.
float shareOfShade(LampSource source, LampFromHere lamp) {
    return source.fade * smoothstep(0.0, 0.15, lamp.falloff) * smoothstep(leastWay(lamp), leastWay(lamp) + 0.3, lamp.distanceToLight);
}
#endif

#ifndef LAMP_ANSWERS
// What a ray from here finds between the surface and a lamp. brightness is what the lamp adds where nothing is in its way.
SEEN rayToLamp(int index, vec4 sphere, vec3 position, vec3 normal, float brightness) {
    g_LightInGrid = lightwork_block_local(stillPosition - fromLamp(sphere));
    readLampMovers(index, lightwork_gridLampMovers, lightwork_gridLampMoversFrom);
#ifdef MOVING
    g_LightCarried = float(readLampCarried(index));
#else
    g_LightClear = readLampClear(index);
#endif
#ifdef RAY_QUERY
    int flags = readLampRays(index);
    u_ShadowData = rayDataOf(flags >> TRACED_LIGHT_SHIFT);
    return tracedShadow(position, normal, brightness, flags);
#else
    return lightwork_has_grid() ? gridLightSeen(position, normal) : 1.0;
#endif
}
#endif

#ifdef LAMP_RELIEF
// What the relief of the texture makes of the light of all lamps, and what they leave in its hollows of the light that was there
// before. It is worked out once for each side that light comes from, and once for what comes from above.
#ifdef LAMP_DEPTH
vec2 reliefUnderLamps(Surface surface, Relief depth, LampSums lamps, vec3 normal, float visibility) {
#else
vec2 reliefUnderLamps(Surface surface, LampSums lamps, vec3 normal, float visibility) {
#endif
    vec3 fromTop = vectorOf(lamps.wayAndStrongest) - wayFromSide(lamps.acrossFrom, false) - wayFromSide(lamps.acrossFrom, true)
            - wayFromSide(lamps.alongFrom, false) - wayFromSide(lamps.alongFrom, true);
    float arriving = 0.0;
    float caught = 0.0;
    float missed = 0.0; // how much of the lamps' light the hollows don't get
    uint keptReach = packHalf2x16(vec2(reachOf(lamps), strongestOf(lamps)));

    for (int side = 0; side < 5; side++) {
        vec3 way = side == 0 ? fromTop : wayFromSide(side < 3 ? lamps.acrossFrom : lamps.alongFrom, (side & 1) == 0);
        float ofSide = length(way);

        if (ofSide <= 1e-3) {
            continue;
        }

        vec3 toLight = way / ofSide;
        float diffuse = max(dot(normal, toLight), 1e-3);
        float reached = diffuse;
#ifdef LAMP_DEPTH
        float relief = applyRelief(surface, depth, normal, toLight, reliefShadow(depth, normal, toLight), reached);
        reached = max(reached, 0.0) * reliefForm(depth, toLight);
#else
        float relief = applyRelief(surface, normal, toLight, reached);
        reached = max(reached, 0.0);
#endif
        arriving += diffuse * ofSide;
        caught += reached * ofSide;
        missed += (1.0 - rakedShade(relief, 1.0)) * ofSide;
    }

    float gain = arriving > 0.0 ? caught / arriving : 1.0;
    float hollows = 1.0;
    missed *= visibility;

    if (missed > 1e-3) {
        // Each lamp darkens what the hollows had before it, light of other lamps included. It is as if all were as bright as the brightest.
        vec2 reach = unpackHalf2x16(keptReach);
        float count = max(reach.x / reach.y, 1.0);
        hollows = pow(max(1.0 - missed / count, 0.0), count);
        gain *= (1.0 - hollows) / missed;
    }

    return vec2(gain, hollows);
}
#endif

void main() {
#if defined(SHADES) || defined(LAMP_RELIEF)
    fragColor = vec4(0.0, 0.0, 0.0, 1.0); // what is there is multiplied by the last
#else
    fragColor = vec4(0.0);
#endif

#ifdef COARSE
    standStill();
#endif

    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_Position);
    vec3 positionDy = dFdy(v_Position);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
#ifdef COARSE
#ifdef TERRAIN
    uvec2 keptFaceColor = stayOnFace(texCoordDx, texCoordDy, positionDx, positionDy, viewPositionDx, viewPositionDy);
#endif
    // From one square of two by two pixels to the next, where everything here goes by single pixels. As they are, textures
    // would be read a level coarser and relief would end half as far away.
    texCoordDx *= 0.5;
    texCoordDy *= 0.5;
    positionDx *= 0.5;
    positionDy *= 0.5;
#endif

    int list = findLamps(v_Position + u_Origin.xyz);

    if (list == 0 || isInWaterMask()) {
        return;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return;
    }
#endif

    float visibility = lightFogFade(v_ViewPosition) * v_Fade;

    if (visibility <= 0.0 || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
        return;
    }

    vec2 atlas = vec2(textureSize(u_BlockTex, 0));
    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);
    // from the pixel to the middle of its texel. Relief can show another one, which is too close by for the light to differ.
    vec3 shift = alignPixel(atlas, v_TexCoord, vec3(0.0), texCoordDx, texCoordDy, positionDx, positionDy);
#ifdef TRANSLUCENT
    const bool isLitThrough = true;
#elif defined(TERRAIN) || defined(SHADES)
    // plants are lit through
    bool isLitThrough = max(abs(normal.x), max(abs(normal.y), abs(normal.z))) < 0.95;
#else
    const bool isLitThrough = false;
#endif

#ifdef LAMP_ANSWERS
#ifdef TERRAIN
    uvec2 answers = lampAnswersHere(normal, pixelsToTexel(atlas, v_TexCoord, texCoordDx, texCoordDy));
#else
    // the texels of a mob are no texels of the blocks, which the pass goes by
    uvec2 answers = lampAnswersHere(normal, vec2(0.0));
#endif
#ifdef LAMP_SOFT
    SoftAnswers softAnswers = softLampAnswers(answers, normal);
#endif
#endif

    // The slopes aren't used until all lamps are added up, and a shader that keeps less runs for more pixels at once. Where a face is
    // seen from its edge they can be more than fits.
    const float MOST = 60000.0;
    uvec2 keptTexSlopes = uvec2(packHalf2x16(clamp(texCoordDx * atlas, -MOST, MOST)), packHalf2x16(clamp(texCoordDy * atlas, -MOST, MOST)));
    positionDx = clamp(positionDx, -MOST, MOST);
    positionDy = clamp(positionDy, -MOST, MOST);
    uvec3 keptSlopes = uvec3(packHalf2x16(positionDx.xy), packHalf2x16(vec2(positionDx.z, positionDy.x)), packHalf2x16(positionDy.yz));
    KEPT_VECTOR keptShift = keepVector(shift, visibility);
#ifdef KEEPS_NORMAL_PACKED
    uint keptNormal = packDirection(normal);
#endif
#if defined(TERRAIN) || defined(SHADE_ONLY)
    uint keptLevels = packHalf2x16(v_LightCoord);
#endif

#ifdef KEEPS_PLAIN
    vec3 mirror = reflect(normalize(stillPosition + shift), normal);
#endif

    LampSums lamps = noLampSums();
#ifdef SHADES
    LampShade shade = noLamps(knownLevel(keptLevels));
    bool hasShade = false;
#endif
#if defined(MOVING) && defined(TERRAIN)
    GameLight game = noGameLight();
#endif
    int last = list + readLampList(list);

    // A list has the lamps of a whole cell, most of which are too far from this place.
    for (int place = list + 1; place <= last; place++) {
        int index = readLampList(place);
#ifdef KEEPS_NORMAL_PACKED
        normal = unpackDirection(keptNormal);
#ifdef SHADES
        shade.known = knownLevel(keptLevels);
#endif
#endif
#if defined(MOVING) && !defined(TERRAIN)
        // what glows itself isn't lit by its own light
        if (index < HIDDEN_LAMPS && (int(u_Origin.w) >> HIDDEN_LAMPS_SHIFT + index & 1) != 0) {
            continue;
        }
#endif

        vec4 sphere = readLampSphere(index);

        if (length(fromLamp(sphere) + normal * 1e-3 + vectorOf(keptShift)) >= sphere.w) {
            continue;
        }

        LampFromHere here = lampFromHere(index, sphere, normal, vectorOf(keptShift));
        vec3 color = lampOf(sphere, here.light).color;
        float diffuse = here.diffuse;
        // the side of the surface that the lamp is on, where that can be the other one
        vec3 litNormal = isLitThrough && diffuse < 0.0 ? -normal : normal;

#if defined(TRANSLUCENT) || defined(MOVING) && defined(TERRAIN)
        // Seen from the other side, light shines through. For plants the game's own light has that of lamps that stand still.
        diffuse = isLitThrough ? abs(diffuse) : diffuse;
#endif

        bool isLighting = diffuse > 0.0 && color != vec3(0.0);

#ifdef SHADES
        // Of the game's own light only the brightest lamp matters. One that can't be brighter than what gets there already changes
        // nothing about it, whatever its shadow is.
        LampSource source = lampSourceOf(here.light);
        float level = levelOf(source.level, here.lightToFrag, normal);
        bool counts = level > 0.0 && (level > shade.brightest || canCount(shade, level));

        if (counts || level > 0.0 && !hasShade) {
            bool isShaded = shade.known > 0.0 && source.fade > 0.0 && here.distanceToLight > leastWay(here);
            hasShade = hasShade || isShaded;
            counts = counts && (isShaded || isLighting);
        }

        bool matters = counts || isLighting;
#elif defined(MOVING) && defined(TERRAIN)
        // the game takes the light of a face from the block in front of it
        float level = max(lampSourceOf(here.light).level - length(here.lightToFrag + litNormal * 0.5) * FALLOFF, 0.0);
        bool counts = diffuse > 0.0 && level > unpackHalf2x16(keptLevels).x / 16.0;
        bool matters = isLighting || level > 0.0;
#else
        const bool counts = false;
        bool matters = isLighting;
#endif

        if (!matters) {
            continue;
        }

        // what would be seen of the lamp if it cast no shadow
        SEEN seen = SEEN(1.0);
        float shadows = lampShadowsOf(here.light);
#ifdef MOVING
        MovingLamp moving = readMovingLamp(index, here.light);
        seen = SEEN(moving.walls > 0 ? pastWalls(moving, -here.toLight, here.distanceToLight) : 1.0);
#endif

#ifdef LAMP_ANSWERS
#ifdef LAMP_SOFT
        float answer = diffuse > 0.0 || isLitThrough ? readSoftAnswer(softAnswers, lampSlotOf(here.light, here.position)) : 1.0;
#else
        float answer = readLampAnswer(answers, lampSlotOf(here.light, here.position));
#endif
        seen = mix(seen, leavesLamp(here.light, here.position) ? answer : 0.0, shadows);
#else
        // A ray from here takes far longer than anything else about a lamp, so there is none where it can't make a difference: for
        // light that is too faint to be seen even as shine, for one that shines on the other side, and past "Most torch shadows".
#ifdef SHADE_ONLY
        float brightness = 0.0;
#else
        float brightness = isLighting ? here.falloff * brightest(color) * max(0.5 * diffuse, 0.1) : 0.0;
#endif

        if (shadows > 0.0 && (counts || brightness >= LEAST_VISIBLE)) {
            // in the game's own light a shadow is as dark however faint the lamp's own is there
            brightness = counts ? 1.0 : brightness;
            // where a shadow is looked up follows "Pixel-locked shadows", the light is the texel's own either way
            vec3 shadowPosition = here.position + (litNormal - normal) * 1e-3 - (lightwork_locked(LIGHTWORK_LOCK_SHADOWS) ? vec3(0.0) : vectorOf(keptShift));
            SEEN answer = rayToLamp(index, sphere, shadowPosition, litNormal, brightness);

            // Everything about the lamp once more, so that nothing of it is kept while the ray is out: that needs the most registers of
            // all here. No ray finds less than nothing, but a compiler that doesn't know it can't tell that all is as it was.
            uint nothing = uint(brightest(answer) < 0.0);
#ifdef KEEPS_NORMAL_PACKED
            keptShift += nothing;
            keptNormal += nothing;
#ifdef SHADES
            keptLevels += nothing;
#endif
            normal = unpackDirection(keptNormal);
#endif
            index = readLampList(place + int(nothing));
            sphere = readLampSphere(index);
            here = lampFromHere(index, sphere, normal, vectorOf(keptShift));
            color = lampOf(sphere, here.light).color;
            diffuse = here.diffuse;
#if defined(TRANSLUCENT) || defined(MOVING) && defined(TERRAIN)
            diffuse = isLitThrough ? abs(diffuse) : diffuse;
#endif
#ifdef SHADES
            shade.known = knownLevel(keptLevels);
            source = lampSourceOf(here.light);
            level = levelOf(source.level, here.lightToFrag, normal);
#endif
            seen = mix(seen, answer, lampShadowsOf(here.light));
        }
#endif

#if defined(MOVING) && defined(TERRAIN)
        SEEN left = movingLampShare(moving.around, seen, max(diffuse, 0.0));
        countGameLight(game, level, moving.count, brightest(left));
#else
        SEEN left = mix(SEEN(1.0), seen, LightworkShadowParams.x);
#endif

#ifndef SHADE_ONLY
        if (isLighting) {
#ifndef KEEPS_PLAIN
            // worked out for each lamp, as there is no room to keep it all along
            vec3 mirror = reflect(normalize(stillPosition + vectorOf(keptShift)), normal);
#endif
            addLamp(lamps, index, left, color * here.falloff * left, here.toLight, diffuse, normal, mirror);
        }
#endif

#ifdef SHADES
        float plain = 0.5 * here.falloff * max(diffuse, 0.0) * dot(color, LUMINANCE);
        float reaches = brightest(seen);

        if (counts) {
            countLamp(shade, level, plain, reachedFace(reaches, isLitThrough ? abs(diffuse) : diffuse), reaches, shareOfShade(source, here));
        } else {
            shade.added += plain;
            shade.reaching += plain * reaches;
        }
#endif
    }

#ifdef LAMP_TINTS
#ifdef LAMP_SOFT
    uint tint = softAnswers.weight >> SOFT_WEIGHT_BITS;
#else
    uint tint = g_LampTint;
#endif
    lamps.light *= unpackLampTint(tint);
    // glass keeps as much of the game's own light away
    float pastGlass = brightest(unpackLampTint(tint));
#ifdef SHADES
    shade.openAndReached = keepPair(pairOf(shade.openAndReached) * vec2(1.0, pastGlass));
    shade.reaching *= pastGlass;
#endif
#if defined(MOVING) && defined(TERRAIN)
    game.reaching *= pastGlass;
#endif
#endif
    bool isLit = lamps.light != vec3(0.0);
    visibility = moreOf(keptShift);
#if defined(TERRAIN) || defined(SHADE_ONLY)
    vec2 lightCoord = unpackHalf2x16(keptLevels);
#endif
    float gameLight = 1.0; // what is left of the game's own light
#ifdef SHADES
    gameLight = hasShade ? leftByLamps(shade, lightCoord) : 1.0;
#endif
#if defined(MOVING) && defined(TERRAIN)
    float known = lightCoord.x / 16.0; // the level of light that is there already
    bool addsGameLight = game.brightest > known;
#else
    const bool addsGameLight = false;
#endif

    if (!isLit && gameLight >= 1.0 && !addsGameLight) {
        return;
    }

    texCoordDx = unpackHalf2x16(keptTexSlopes.x) / atlas;
    texCoordDy = unpackHalf2x16(keptTexSlopes.y) / atlas;

#if defined(SHADES) && !defined(RELIEF_EDGES)
    // Only shadows get here, as around glowstone. They darken whatever is seen, so nothing has to be known about that but its holes.
    if (!isLit) {
        vec4 color = textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy);
#ifdef LAYERS
        color = withLayersBelow(color, u_Surface.y);
#endif
        fragColor.a = color.a >= 0.1 ? mix(1.0, gameLight, visibility) : 1.0;
        return;
    }
#endif

#ifndef SHADE_ONLY
    // The relief and what lies on the block take the most registers of all here to work out, so what is kept meanwhile is packed.
    uvec2 keptLight = uvec2(packHalf2x16(lamps.light.rg), packHalf2x16(vec2(lamps.light.b, 0.0)));
    vec3 toMiddle = vectorOf(keptShift);
    uvec2 keptMiddle = uvec2(packHalf2x16(toMiddle.xy), packHalf2x16(vec2(toMiddle.z, 0.0)));
    uint keptShade = packHalf2x16(vec2(gameLight, visibility));
#ifdef LAMP_TINTS
    // in the halves that are free
    keptLight.y |= tint << 16;
    keptMiddle.y |= tint & 0xFFFF0000u;
#endif
#if defined(MOVING) && defined(TERRAIN)
    // three numbers in the place of the five that it is worked out from
    vec3 added = gameLightOf(game, known, lightCoord);
    uvec2 keptAdded = uvec2(packHalf2x16(added.rg), packHalf2x16(vec2(added.b, 0.0)));
#endif
    Shining kept = lamps.shining;

    vec2 slopes = unpackHalf2x16(keptSlopes.y);
    positionDx = vec3(unpackHalf2x16(keptSlopes.x), slopes.x);
    positionDy = vec3(slopes.y, unpackHalf2x16(keptSlopes.z));

#ifdef LAMP_DEPTH
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, stillPosition, positionDx, positionDy, normal);
    vec2 texCoord = depth.texCoord;
#else
#define texCoord v_TexCoord
#endif
#ifdef LAMP_DEPTH
    Surface surface = surfaceOf(textureGrad(u_SurfaceTex, texCoord, texCoordDx, texCoordDy), normalizeOrZero(depth.alongU), normalizeOrZero(depth.alongV));
#elif defined(LAMP_RELIEF) || defined(FAUX_PBR)
    Surface surface = readSurface(texCoord, texCoordDx, texCoordDy, positionDx, positionDy);
#endif
#ifdef LAMP_RELIEF
    // a lamp on its own needs no sides
    if (strongestOf(lamps) > 0.999 * reachOf(lamps)) {
        lamps.acrossFrom = uvec3(0u);
        lamps.alongFrom = uvec3(0u);
    }

#ifdef LAMP_DEPTH
    uint keptRelief = packHalf2x16(reliefUnderLamps(surface, depth, lamps, normal, unpackHalf2x16(keptShade).y));
#else
    uint keptRelief = packHalf2x16(reliefUnderLamps(surface, lamps, normal, unpackHalf2x16(keptShade).y));
#endif
    slopes = unpackHalf2x16(keptSlopes.y);
    positionDx = vec3(unpackHalf2x16(keptSlopes.x), slopes.x);
    positionDy = vec3(slopes.y, unpackHalf2x16(keptSlopes.z));
#endif
#ifdef FAUX_PBR
    uvec2 keptSurface = uvec2(packHalf2x16(surface.tilt.xy), packHalf2x16(vec2(surface.tilt.z, surface.roughness)));
#endif

    float material = textureGrad(u_MaterialTex, texCoord, texCoordDx, texCoordDy).r;
    vec4 color = textureGrad(u_BlockTex, texCoord, texCoordDx, texCoordDy);
#ifdef TERRAIN
#ifdef COARSE
    vec4 faceColor = vec4(unpackHalf2x16(keptFaceColor.x), unpackHalf2x16(keptFaceColor.y));
#else
    vec4 faceColor = lightwork_ease_corner_shade(v_Color);
#endif
    color *= faceColor;
    bool isBuried = coverTerrain(color, faceColor, stillPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, lightCoord);
    material = isBuried ? 0.0 : material;
#if defined(RELIEF_EDGES) && defined(LAMP_DEPTH)
    // the terrain isn't there
    if (depth.isOpen && !isBuried) {
        return;
    }
#endif
#else
    color *= v_Color;
#endif
#ifdef LAYERS
    color = withLayersBelow(color, u_Surface.y);
#endif

    vec2 ofShade = unpackHalf2x16(keptShade);
#ifdef LAMP_RELIEF
    // what lies on a block fills its relief
    vec2 ofRelief = isBuried ? vec2(1.0) : unpackHalf2x16(keptRelief);
#else
    const vec2 ofRelief = vec2(1.0);
#endif
#ifdef SHADES
    // holes in leaves and models show what is behind them, which has shadows of its own
    fragColor.a = color.a >= 0.1 ? mix(1.0, ofShade.x, ofShade.y) : 1.0;
#endif
#ifdef LAMP_RELIEF
    fragColor.a *= mix(1.0, ofRelief.y, color.a);
#endif

    vec3 light = vec3(0.0);

    if (isLit) {
        light = color.rgb * vec3(unpackHalf2x16(keptLight.x), unpackHalf2x16(keptLight.y).x) * (0.5 * color.a * ofRelief.x);

        toMiddle = vec3(unpackHalf2x16(keptMiddle.x), unpackHalf2x16(keptMiddle.y).x);
        int shiningLamp = numberOf(kept);
        vec4 sphere = readLampSphere(shiningLamp);
        Lamp shining = lampOf(sphere, readLampLight(shiningLamp));
        vec3 cameraToFrag = stillPosition + toMiddle;
        vec3 toShining = -(fromLamp(sphere) + toMiddle);
        float distanceToLight = length(toShining);
        toShining /= distanceToLight;
        vec3 shine = vec3(0.0);

        // most ground has none
        if (material > 0.0) {
            float specularDistance = distance(toShining, reflect(normalize(cameraToFrag), normal)) * distanceToLight;
            float diffuse = dot(normal, toShining);
#ifdef TRANSLUCENT
            diffuse = abs(diffuse);
#endif
            shine += color.rgb * (2.0 * exp(-specularDistance * u_Surface.z) * material * u_Surface.w * color.a * max(diffuse, 0.0));
        }
#ifdef FAUX_PBR
        // reflected by the side that is seen, however clear the block is
        if (dot(normal, toShining) > 0.0) {
            vec2 tiltAndRoughness = unpackHalf2x16(keptSurface.y);
            Surface shiny = coverSurface(Surface(vec3(unpackHalf2x16(keptSurface.x), tiltAndRoughness.x), tiltAndRoughness.y, 0.0), isBuried);
            shine += highlight(shiny, normal, -normalize(cameraToFrag), toShining, color.rgb) * min(color.a * 2.0, 1.0);
        }
#endif
        shine *= seenOf(kept);
#ifdef LAMP_TINTS
        shine *= unpackLampTint(keptLight.y >> 16 | keptMiddle.y & 0xFFFF0000u);
#endif
        light += shine * shining.color * max(1.0 - distanceToLight / shining.radius, 0.0);
    }

#if defined(MOVING) && defined(TERRAIN)
    light += color.rgb * vec3(unpackHalf2x16(keptAdded.x), unpackHalf2x16(keptAdded.y).x) * (color.a * ofRelief.y);
#endif
    fragColor.rgb = lightwork_smooth_gradient(asOnScreen(light * ofShade.y), 0.5);
#endif
}
