// Shadows of terrain and mobs from hardware ray queries, see docs/RT-DESIGN.md. The extensions are enabled at the top of
// lamps_together/render_ray_query.fsh, dynamic_light/render_ray_query.fsh and lamp_rays/answers.fsh. u_ShadowData and grid_light.glsl come before this.
#include <lightwork:traced_terrain.glsl>
#include <lightwork:traced_mobs.glsl>

layout(buffer_reference, std430, buffer_reference_align = 16) readonly buffer TracedLight {
    vec3 position; // relative to the origin of the structure
    float unused;
    uvec2 sections;
    uvec2 mobScene;
    uvec2 mobTable;
    uint alsoUnused;
    uint mobMask; // see MobMasks
};

const int FLAG_ONLY_EDGES = 8;
const int FLAG_MOBS = 16;
const int FLAG_CASTS_ONLY = 128; // the lamp adds no light, only its shadows are drawn

// a ray ends this far before the lamp, in blocks
const float LEAST_RAY = 0.05;
// light that adds less than this to the screen isn't worth a hardware ray for a mob
const float FAINT_FOR_MOBS = 3.0 / 255.0;

// One hard ray to the light in u_ShadowData. brightness is what the light adds to the screen where nothing is in its way.
vec3 tracedShadow(vec3 lightToFrag, vec3 normal, float brightness, int flags) {
    TracedLight light = TracedLight(u_ShadowData.zw);

    // A grid ray first: it knows every block, and of a mob only that its box is in the way. A hardware ray follows
    // where that is the case, for the mob as it is drawn. In the few frames of a new world before there is a grid
    // nothing casts a shadow.
    bool isKnown = (flags & FLAG_ONLY_EDGES) != 0;

    if (isKnown) {
        if (!lightwork_has_grid()) {
            return vec3(1.0);
        }

        bool tracesMobs = (flags & FLAG_MOBS) != 0 && (brightness >= FAINT_FOR_MOBS || (flags & FLAG_CASTS_ONLY) != 0);
        lightwork_gridSkipsMovers = tracesMobs;
        float seen = gridLightSeen(lightToFrag, normal);
        lightwork_gridSkipsMovers = false;

        if (seen <= 0.0 || !tracesMobs || !lightwork_gridMetMover) {
            return vec3(seen);
        }
    }

    vec3 toLight = -lightToFrag - normal * RAY_OFFSET;
    float distanceToLight = length(toLight);

    if (distanceToLight <= LEAST_RAY) {
        return vec3(1.0);
    }

    vec3 direction = toLight / distanceToLight;
    vec3 transmitted = vec3(1.0);
    float rayLength = distanceToLight - LEAST_RAY;

    if ((flags & FLAG_MOBS) != 0) {
        transmitted = lightPastMobs(light.mobScene, light.mobTable, light.mobMask, light.position - toLight, direction, rayLength);

        if (isKnown || transmitted == vec3(0.0)) {
            return transmitted;
        }
    }

    return transmitted * lightAlongRay(u_ShadowData.xy, light.sections, MASK_TERRAIN | MASK_PLANTS, light.position - toLight, direction, rayLength);
}
