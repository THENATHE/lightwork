#ifndef LIGHTWORK_HOOKS_GLSL
#define LIGHTWORK_HOOKS_GLSL

// Feature hooks. Each phase-2 stream owns one file under hooks/ and fills in its functions; this
// file only wires them in, so streams never edit the same file. The call order in the terrain and
// entity shaders is:
//   vertex:   lightwork_vegetation_offset          (vegetation)
//             lightwork_hanging_offset             (vegetation: swinging lanterns, chains and hanging signs)
//   fragment: lightwork_glass_surface              (particles-weather: weather on glass, on the texture's
//                                             colour before the cut-out test and lighting)
//             lightwork_ground_leaves              (vegetation: leaves under trees, on the texture's colour
//                                             after the cut-out test, before lighting)
//             lightwork_snow_cover                 (snowleaves099: snow on leaves and under trees, on the
//                                             texture's colour after the leaves under trees, terrain only)
//             lightwork_ambient_coord              (the lighting module's light volume, near terrain with Sodium only,
//                                             included by its shader: the light coordinate, before the shadows and the light)
//             lightwork_read_ambient_bounce        (the same: reads the bounced light, before the shadows)
//             lightwork_ambient_bounce             (the same: adds it, right after the light)
//             lightwork_water_surface              (water: colour, reflections, foam, caustics)
//             lightwork_water_oit_alpha            (water: in the Improved Transparency alpha-only stages
//                                             instead, the alpha the colour stage gives water)
//             lightwork_puddles                    (rain099: puddles in the rain, terrain only)
//             lightwork_mirrors                    (reflections other than Current, only in their own pipelines: ice, metal,
//                                             polished stone, stained glass and puddles, terrain only)
//             lightwork_light_surface              (light-post: enhanced light, glint)
//             lightwork_fog                        (sky-fog: replaces vanilla's fog when it returns true)
#include <lightwork:surface.glsl>
#include <lightwork:hooks/vegetation.glsl>
#include <lightwork:hooks/water.glsl>
#include <lightwork:hooks/puddles.glsl>
#include <lightwork:hooks/mirrors.glsl>
#include <lightwork:hooks/snow.glsl>
#include <lightwork:hooks/glass.glsl>
#include <lightwork:hooks/light_post.glsl>
#include <lightwork:hooks/sky_fog.glsl>
#include <lightwork:hand_alpha.glsl>

#endif
