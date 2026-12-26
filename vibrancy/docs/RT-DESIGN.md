# Hardware ray traced shadows: design

Block lights can take their terrain shadows from the graphics card's ray tracing units instead of shadow maps. The setting is off by default, and shadow maps stay as the fallback. It can be turned on and off while the game runs, see [Asking for the features](#asking-for-the-features). Global illumination has a "Ray Traced" choice that uses the same structures, see [Global illumination](#global-illumination). Every change made for this is listed in [changes/hardware-ray-tracing.md](changes/hardware-ray-tracing.md).

- **It is still not faster than shadow maps**, but on the one card tested most of the extra cost is gone. See [Measured](#measured).
- **What it gives:** shadow edges at the resolution of the screen, thin geometry such as grass and leaves without the gaps of a 90 degree map, no shadow bias at the foot of walls, and the colours of several panes of glass behind each other.
- **Tested on one machine only:** AMD RX 9070 XT, RADV (Mesa 26.3.2), Linux.

An earlier prototype (`rt-spike/`, not part of the mod) showed that this was possible. [Differences from the prototype](#differences-from-the-prototype) lists what was dropped and why.

## How it works

`rt/RayQueryProvider` implements `render/LightShadowProvider`, next to `ShadowMapProvider`. The two only differ in one GLSL function, `terrainShadow`. Light selection, limits, colour, falloff, specular, flicker, fog, blending and entity shadows are the same code for both.

1. **Features.** At every start the mod adds one entry to `VulkanFeatureSets.optionalFeatureSets()`: the extensions `VK_KHR_acceleration_structure`, `VK_KHR_ray_query` and `VK_KHR_deferred_host_operations`, and the features `accelerationStructure`, `rayQuery` and `bufferDeviceAddress`. The game enables an optional set only where the device has all of it, so other devices start as usual.
2. **Sections.** The nearest lights, on screen or not, decide which 16x16x16 sections are needed (`SectionSelection`). At most 1024 sections are kept.
3. **Meshing.** `SectionMesher` runs the game's own `SectionCompiler` for them on up to three background threads. The compiler keeps nothing between sections but what it has for each thread, only the buffers it fills are handed out to one at a time.
4. **Structures.** Each section becomes a bottom-level structure with up to two geometries: opaque quads, and quads that need a texture lookup. It is compacted once its final size is known. One top-level structure places the sections, and is rebuilt only when something in it changes.
5. **Shading.** The game's terrain is redrawn per light inside the main render pass, as with shadow maps. The fragment shader looks at the light's shadow map first, and sends one ray from the surface to the light where that leaves doubt.

### Looking at the shadow map first

Most pixels are clearly lit or clearly in shadow, and a ray would only confirm that. `isKnownFromShadowMap` in `ray_query_term.glsl` sorts them out:

- It reads the 4x4 texels around the point and compares each with the plane of the surface, not with a single depth. No bias is needed, and a surface does not shade itself at grazing angles.
- No texel covered means lit, all covered means shadow. Anything in between is an edge and gets a ray. So does everything behind coloured glass or water, as the map only has one layer.
- At the seams between the six faces of a map the texels are taken from the same face.
- The closest thing found also tells how far the ray has to go. It ends just behind that instead of at the light.
- Light that adds less than 3 of 255 to the pixel takes the map's answer even at an edge.
- A map that is waiting to be drawn again is not used. That light gets a ray for every pixel until then.

The maps are the ones the mod keeps anyway, with the same limit of redraws per frame. "Rays Only at Shadow Edges" turns all of this off.

### Which lights are ray traced

`RayBudget` takes the nearest lights up to `rayTracing.maxLights` and `rayTracing.distance`, on screen or not. The rest use their shadow maps. A light that changes sides is drawn with both for half a second.

### The ray

- It only counts faces turned towards the light, as the shadow map raster does. A closed block is hit once instead of twice, and a lamp does not shade itself.
- It starts 0.003 blocks off the surface, because corners in the structure are rounded to 1/1024 block, and ends 0.05 blocks before the light, which is the near plane of the shadow maps.
- Opaque quads end it in hardware. Cutout texels end it from alpha 0.5, as in Sodium's material.
- Translucent quads from alpha 0.1 multiply the light by `mix(texel.rgb, 1, texel.a)`. Every layer counts. Shadow maps only keep the layer nearest to the light.
- Water needs no rule of its own, see below.
- Lookups use the top mip level of the mod's transmission atlas.

### Water

There is one rule for both kinds of shadow. `render/WaterTransmission.java` weakens the water sprites when the transmission atlas is built, and rays read the same atlas. Neither the shader nor the structure knows what water is, and a second rule here would weaken it twice. See [rendering features](changes/render-features.md).

### How the structure reaches the shader

The game cannot bind acceleration structures or storage buffers. GLSL can make an `accelerationStructureEXT` from a 64 bit address, so addresses travel in the push constants. `u_ShadowData` has two of them:

| Part | Address of |
|---|---|
| `xy` | the top-level structure |
| `zw` | a 32 byte record of the light: position relative to the structure's origin, and the address of the section table |

It comes last in the push constants, so the light's own part can grow. Every device has 128 bytes, and a block light uses 80 of them: 64 for the light and 16 for the addresses. No Vulkan pipeline or descriptor set of our own is needed.

`GL_EXT_ray_query` needs `#version 460`, which can stand neither in an `#ifdef` nor in an include. There are two files therefore, `raytraced_light/render.fsh` with version 330 for shadow maps and `render_ray_query.fsh` with 460. Both only include `block_light_surface.glsl`, which has all the code. The second one is never compiled unless ray tracing runs. `LightShadowProvider.fragmentShader` says which one a provider needs.

### Asking for the features

The Vulkan device is made once, when the game starts, and what it can do is fixed from then on. So every start asks for the features, whether a setting uses them or not, and ray tracing can be turned on and off at any time. Asking costs nothing by itself: there is no `TracedScene`, no memory and no draw of ray tracing until a setting wants rays, and the shaders with rays in them are only compiled then.

- **Order at start:** Fabric runs the mod's entrypoint before the game makes the device. `RayTracing.init()` registers the features with Headroom's `OptionalFeatures`, which adds them to the game's list of optional features. The game enables an optional set only where the device has every extension and feature in it.
- **Turned on:** the scene is made in the next frame. It reads chunks from the level when it needs them, so those that were loaded long before are in it. Lights keep their shadow maps until their sections are built.
- **Turned off:** takes effect in the next frame and frees everything.

Until 2.0.0-alpha.3 the features were only asked for if a setting had been on at the start, because a driver that has trouble with them would otherwise affect players who never use ray tracing. `StartGuard` takes care of that now.

#### When a driver crashes over it

A crash while the device is made, or in the first frames, takes the game with it, and nothing can catch it. `StartGuard` makes sure that it doesn't happen at every start:

| Start | What happens |
|---|---|
| Any | Right before the device is made, and only if it has the features, `config/lightwork-ray-tracing-start.json` is written with the graphics card and its driver. The third frame removes it, when the first one is sure to have gone through the graphics card |
| After one that left the file behind | The features are not asked for. The log says so once, and the rows that need rays say why. Shadow maps are used |
| The one after that | Asks again |
| After that one failed as well | They stay out. The rows show Retry, which has the next start ask once more. Another graphics card or driver version does so by itself |

So a driver that always crashes costs two starts, the first and the third. Without the limit it would be every second start for good.

What it can't do:

- Tell what ended the game. A player who closes it in the first moments, or another mod that crashes it there, costs one session without rays.
- Help against a crash that comes later, such as when the first structure is built or a shader with rays is compiled. That can only happen after a setting was turned on.
- Protect a game that can't write to its config folder. It asks for the features without a note, and says so in the log.

### Where the geometry comes from

| Option | Why not, or why |
|---|---|
| Capture while the renderer meshes | Both renderers mesh only what the camera has seen, but shadows need the rest too. Both mesh again when only light levels change |
| Decode Sodium's buffers | The same gaps, and tied to a private format |
| **A `SectionCompiler` run of our own (chosen)** | Needs no Sodium mixin. Only block changes trigger it. It costs duplicate meshing, off the render thread and only near lights |

`OpaqueQuads` then joins solid, whole block faces that lie next to each other in the same plane into rectangles. Only their shape counts, since they stop light whatever their texture. Corners are 16 bit integers and are dropped after the build. Quads that are not solid keep 20 bytes for shading (texture coordinates, tint and kind).

### Lifetime and synchronisation

- The game's memory allocator was created without buffer address support. `DeviceMemory`, which is part of Headroom's Vulkan layer (`com.thenathe.headroom.vulkan`) like `DeviceCopies` and `Barriers`, has a second VMA allocator.
- Everything is released through `VulkanCommandEncoder.queueForDestroy`, which runs after the submission that could still use it. Nothing waits for the graphics card, not even when ray tracing is turned off.
- Build commands go into a transient command buffer submitted before the frame's render pass. Barriers cover copy to build, build to build, and build to fragment shader.
- Structures belong to a level and a set of block models, fluid models, block colours and the leaves setting. If any of these is replaced (dimension change, rejoin, resource reload, graphics setting), all sections are made again. Lights use shadow maps until theirs are ready.
- Positions are relative to an origin that moves once the camera is more than 64 blocks away, so that floats stay precise far from the world's centre.

## Fallback to shadow maps

| Case | What happens |
|---|---|
| Setting off | Shadow maps. Everything of ray tracing is freed |
| Left out of this start, as an earlier one crashed | Shadow maps until the next start. One log line with the reason, see [above](#when-a-driver-crashes-over-it) |
| Not supported (missing extension or feature, changed game classes) | Shadow maps. One log line with the reason |
| Exception while starting or updating | Shadow maps from the same frame on. One log line with the stack trace. Turning the setting off and on tries again |
| Single light not ready: still building, next to chunks that are not loaded, or beyond 1024 sections | This light uses a shadow map, next to ray traced ones |
| Light beyond the number or distance chosen by the player | The same |
| Lost graphics device | Not covered. The game does not survive that either |

When ray tracing goes away, the shadow maps of all visible lights are drawn in one frame, ignoring the usual budget. No light goes missing, but with many lights that frame can take noticeably longer.

### For the settings screen

| | |
|---|---|
| `VibrancySettings.hardwareRayTracing` | Boolean, default false. Read every frame |
| `RayTracing.isAvailable()` | Whether it can be used in this session. Does not change while the game runs |
| `RayTracing.startState()` | Whether this start left it out after one that failed. `tryNextStart()` is for the Retry button |
| `RayTracing.unavailableReason()` | Text for the player, or null |
| `maxRayTracedLights`, `rayTracedLightDistance`, `raysOnlyAtShadowEdges` | Read every frame |
| `RayTracing.getFailure()` | Why it stopped although supported, or null |

Call all of them on the render thread, after the graphics device exists.

System properties for tests: `vibrancy.rt.disable=true` leaves the Vulkan device as the game makes it. `vibrancy.rt.simulateMissing=true` asks for an extension that does not exist.

## Global illumination

What "Ray Traced" does with the light, and what it costs, is in [changes/ambient-light.md](changes/ambient-light.md#ray-traced). This is how it fits into the code here.

- **One scene for both.** `TracedScene` owns the mesher, the structures and `TracedTerrain`, and exists while either feature wants it. Shadows can be off, then `RayQueryProvider` isn't used and lights keep their shadow maps.
- **More sections.** The structure also holds everything up to 5 sections from the camera to the sides and 3 up and down. These don't count towards the 1024 sections for lights.
- **Faces.** `SectionSurfaces` finds the faces of a section in the same mesh. They go into one more buffer per section, whose address is in the section's record (`TracedSection.surfaces`), so a ray that hits something finds the page with that surface's light.
- **Plants apart.** With global illumination on, quads that no surface comes from (grass, flowers, torches) go into a second structure per section with `MASK_PLANTS`. Shadow rays look for both masks, bounced light only for `MASK_TERRAIN`.
- **No compute shaders.** The game's API has none, so the light is worked out by drawing one small rectangle per face into textures, before the game's main pass. Addresses are push constants, as for shadows. `DeviceCopies` has the buffers written each frame.
- **Failure.** An exception in either feature stops the scene for both.

## Entities

Mobs, players, item frames, chests and all else in `EntityGeometry` get their shadows from `EntityShadowMaps` unless **Mob shadows by rays** (`shadows.mobs_traced`, here `rayTracing.entityShadowMethod`) is on. It is off by default, and then none of what follows exists: `RayQueryProvider` makes a `MobScene` when it is turned on and closes it when it is turned off.

**Which lights.** The nearest on screen, up to the limits that entity shadow maps have (`entityShadows.maxLights`, `entityShadows.distance`), and only those that rays are ready for and whose mobs have all been built once. For these `hasEntityShadows` is true. All others keep an entity shadow map, and both together never go beyond the limit. A light that fades from its map to rays is drawn with both. While Darkness is above 0 the ray traced ones keep their map as well, as shadows in the game's own light always come from maps.

**What is in the scene.** `EntityGeometry` shows its models to a `ModelReader` just before they are uploaded. That is the same list that shadow maps are drawn from, so whoever is hidden, left out or too far away is missing here as well, what is only out of sight is there, and armour, held items and poses of other mods need nothing of their own. `MobScene` reads those that the light of a lamp can reach.

**Structures.** Each mob has a bottom-level structure around the middle of its bounds and a few bytes for each quad that isn't solid. They are in a top-level structure of their own beside that of the terrain, so nothing about the terrain is built again when a mob takes a step. `MobModels` decides what to do in a frame:

| A mob | Costs |
| --- | --- |
| stands still, up to 1/256 block | nothing |
| moves without changing its pose | a new place in the small top-level structure |
| changes its pose | its structure built again in the same memory |
| dies, is hidden or leaves | out of the scene in the same frame, its memory is freed 200 frames later |

Structures are built anew rather than refitted: they are small, made with the flags for fast building, and a refitted one gets worse with every step.

**The limit for a crowd.** Builds have a `RayPace` of their own, which measures how long triangles take and gives them the part of the frame that calm bounced light gets. What doesn't fit keeps its last pose. Mobs that were never built come first, then those that have waited longest for their distance. `-Dvibrancy.rt.mostMobTriangles` sets a lower limit for tests.

**Textures.** Rays need the texture of what they meet, and the game can neither bind a list of textures nor copy from one of its own. `MobTextures` draws each one once into a texture that can be copied from, reads it back a few frames later, and keeps it in a buffer whose address is with the quads. With the texture known, a quad that is solid everywhere needs no look at it at all, and one that is empty everywhere is left out. Until then cutouts count as solid. A texture that changes in place, such as a map in a frame, is not read again. Textures above 2048 are read at that size.

**The ray.** `traced_mobs.glsl` has the rules of the shadow maps: only sides facing the light count, from an alpha of 0.1 a model stops light, and slimes and the like tint it up to 0.95. The ray starts 0.06 blocks from the surface, as a mob can be a frame ahead of its structure. The terrain's shadow map doesn't know about mobs, so near a mob every lit pixel of a light needs this ray, also with Rays Only at Shadow Edges. What the map or an earlier ray has found to be dark needs none.

**Who carries a light** can be left out of it (`hiddenEntities` of a light). `MobMasks` gives such a light one of six spare bits of the instance mask, and takes that bit from the mobs it leaves out. Its rays ask for that bit, all others for the one of every mob that lamps can reach. The sun has a bit of its own, so it still sees who is hidden from a lamp. When there are no bits left the light keeps its entity shadow map.

**Not from rays:** mobs don't stand in the way of bounced light.

**When it fails**, mobs go back to shadow maps and the terrain keeps its rays. The log and the setting say why, and choosing shadow maps and then rays again tries once more.

## The sun and moon

With **Sun and moon shadows** (`lighting.traced_sun`) at Ray Traced, rays decide what the sun and moon light near the camera, for every shader that asks. How that fits with the other ways of doing it is in "The sun and moon" in `docs/ARCHITECTURE.md`; this is the part in here.

**What is in the scene.** `TracedTerrain` also gets the sections around the camera, 5 to each side and 4 up and down, beside those of lamps and global illumination. `SunCoverage` is the box of those that are complete. It grows from the camera's section side by side, so a missing row only costs its own side. Only points in the box are traced, and maps take over within 8 blocks of its sides and between 48 and 64 blocks from the camera.

**The record.** `SunRays` makes a new `TracedSun` for each frame, before the level is drawn, and gives its address to LiteLights' frame block. It is zero until `RayQueryProvider.update` has brought the scene up to date, and stays that way when the scene has nothing yet or something fails.

**The ray** (`traced_sun.glsl`) has the rules of the lamps' rays, with these differences:

- It goes to the side of the box. What lies beyond is looked up on LiteLights' sun map, 4 blocks before the point where the ray leaves, because the map's bias would skip a thin wall right behind it: a point keeps its place on that map all the way to the sun, so the shadow of a mountain is as sharp there as at the surface, and no seam shows.
- On faces turned away from the sun it starts just below the surface. Leaves and flowers have their back in the same place as their front, and would shade it. A solid block still shades itself.
- On what sways it starts from where the surface is without wind (`lite_stillPosition`), because the scene holds plants and leaves still. From where the wind has moved them, the sides of trees and blades of grass were in their own shadow.
- Light that grazes a wall isn't blocked by it. The sun never leaves the plane of walls that face north and south.
- The colour of glass is returned beside how much is seen, so shadows are as dark as in the other modes.

**Moving with the sun.** Rays have the direction of the sun in this frame, as they need nothing drawn again for it. That alone isn't smooth while shadows are locked to the pixels of textures: a pixel is lit or it isn't, so whole rows of them went dark at once, about one a second. So each ray stays where it is while the sun moves on by 0.6 degrees and then jumps to the front (`TracedSun.turn` and `phase`). The rays do that at evenly spread times and count for less the closer they are to jumping, not at all when they do, so every pixel fades. With one ray for each shadow this takes a second one, only while the sun moves and shadows are locked to pixels. With more there are as many as before.

**Soft shadows.** With more than one ray for each shadow the sun is a disc, spread over by the same spiral as a lamp's. Its size is fixed (`SunRays.SUN_SIZE`, 0.012 of the distance, two and a half times the real sun): edges are sharp at the foot of a wall and 24 cm wide from ten blocks up. Softness is only for lamps.

**Mobs** are in the scene of [Entities](#entities) when Mob shadows by rays is on. The sun reaches others than lamps do and has a setting of its own, so they carry `MASK_SUN_ENTITIES` for it.

**Every pixel gets its rays,** unless **Sun rays only at shadow edges** (`shadows.sun_rays_at_edges`, off) is on. The sun's light is added in the terrain's own shader, so a pixel asks once.

With that setting on, `sunFromMap` looks at 16 texels of LiteLights' sun map around the point first, further apart where the map is finer than its own errors, or at 32 places over the sun's disc with soft shadows. If all of them agree the map's answer holds and no ray is sent, and what faces away from the sun gets none either. Only where they don't agree rays are sent. What it costs is light through holes smaller than the gaps between those places: single bright texels under leaves and beside bushes are missing. In generated land 0.4 to 0.7 % of the pixels are clearly different where there are plants, on open ground next to none, which is why it is off. It also saves less than one would think: 2 to 4 % of the graphics card's time with one ray and 11 to 14 % with sixteen, as rays over open ground were cheap already (both measured while a second shader asked again and the map was finer next to the camera) and those in grass and leaves are the ones that stay. Leaving out the rays for mobs changes nothing.

**Without any maps** (`shadows.sun_traced_everywhere`, off) the scene is as large as shadows reach. `SunSections` goes through the chunks around the camera, nearest first and 64 a frame, and takes the sections with blocks that light of the sky gets to or that are next to one of those: a ray that starts in the open ends at the surface, so caves and the ground below can stay out. It looks again at a chunk whose blocks or sky light changed. To the east and west it goes four chunks further than to the north and south, for what a low sun shines past, and it stops at 12,288 sections. When the row is off it holds nothing.

There is nobody to ask about what isn't there, so `SunCoverage.everything` is the box whether it is filled or not, and a place whose surroundings are still being built is lit until they are. `isSunComplete` says when all of it is there. The reach in the record is longer than the shadows', so that the share of rays is 1 up to where `lite_shadow_distance_fade` has ended them, also seen from high up. Lamps get 4,096 sections instead of 1,024, as one that didn't fit would have no shadow at all.

**Two scenes.** A change to any section builds the scene of all sections again, as it always has, and with ten times as many of them that was ten times the work in every frame of a flight. So `TracedTerrain` tells the sections apart that only cast shadows of the sun: those that are neither around the camera (what bounced light and reflections reach, and two sections each way at least) nor within reach of a lamp.

- They are meshed without `SectionSurfaces` and `SectionLooks`, and have no buffer for the light in them. Bounced light and reflections never read those of a section that far away. A section that comes near is meshed once more with them, and one that has been far for ten seconds lets go of them. `isBuiltWithLooks` is what reflections ask, so that their box only grows over sections they can show.
- They are in a second top-level structure, `farScene` of `AccelerationStructures`, which is built at most every 250 ms, and at once when the origin moves. The first scene is as small as with the row off and still follows every change in the frame it happens: it stands in for the far one with what that hasn't been built with yet, so a new or changed section casts its shadow at once. What the far scene was built from stays until it is built again, also when its owner lets go of it (`Section.keptBy`), so the old shadow of a far section that changed can stay for a quarter of a second.
- Rays to the sun go through one scene and then the other (`lightAlongRay` with two scenes in `traced_terrain.glsl`): those of surfaces, of sunbeams and of bounced light. Lamps, reflections and the rays bounced light gathers with only know the first, as before the row there was nothing else.

With the row off no section is far, and there is no second scene. A ray that finds the sun pays for the second one with about 0.05 ms of a frame at 1920 by 1080; what it saves grows with the scene, and at 16 chunks the two are even (`docs/QA.md`, "A scene of its own for far land").

**When it fails**, the sun goes back to the map and all other rays go on. Try Again on the row starts over. Without maps, any failure brings all of them back.

## Reflections

With **Reflections** (`water.reflection_kind`) at Ray Traced, water, ice, puddles and smooth blocks send one ray for each pixel. What they do before and after it is in "Reflections" in `docs/ARCHITECTURE.md`; this is the part in here.

**The scene** is the one of the sun: the sections around the camera, 5 to each side and 4 up and down, and the box of those that are complete (`SunCoverage`). `ReflectedScene` writes a `TracedReflections` record for each frame, like `SunRays` does. A ray ends at `water.reflection_reach` or at the side of the box, and what it met in its last 8 blocks fades into what the screen has.

**What a hit looks like.** The quads of opaque blocks are joined over many blocks and carry no texture, so `SectionLooks` keeps a table for each section: for each block which sides it has, and for each side its place in the block atlas, its colour and the light it gives off. The shader finds the block by where the ray ended and the side by a byte that each quad has. Cutouts have texture coordinates of their own already. Only one quad stands for each side of a block, so the overlay on the side of grass is missing.

**Its light.** Lamps and the sky come from the game's light in and around the section, 18 x 18 x 18 bytes, blended between blocks like Smooth Lighting, which also gives the darker corners. The light changes without the blocks doing so, so it is sent on its own, for at most three sections a frame. The sun and its shadow come from LiteLights' kept map, with the same functions as the land's (`lite_world_light`, `lite_add_sun_in_first_draw`): no second ray. Where the camera sees the same place, the colour is taken from the picture instead, which has everything on it.

**One nearest layer** of glass or water is laid over what is behind it.

**What isn't in it:** mobs, chests and other block entities, items and particles are found on the screen only, so those that are off the screen are missing. Neither are reflections in reflections, relief, mist between the mirror and what is in it, or the light that Vibrancy's lamps and bounced light add to places off the screen.

**When it fails** or while the scene is empty, the same frame goes by the screen.

## Soft shadows

With more than one **ray for each shadow** (`shadows.rays`) a lamp is a disc with the radius `shadows.light_size` instead of a point. `traced_penumbra.glsl` spreads the rays over the disc in a spiral, turned by a number that depends on nothing but the texel in the world, so the picture stands still and doesn't change with the camera. Rays end before the lamp, by its size, so that its own model isn't in their way. One ray is the default, and it goes to the middle of the lamp unless shadows are softer with distance.

**Soften shadow edges** and **Softer with distance** (`shadows.soften_edges`, `shadows.softer_with_distance`, Lightwork's) make one ray do for a soft edge. The four pixels of a 2x2 square send their rays from or to different places and take the average of all four, by the derivatives a fragment shader has of its neighbours (`shared_rays.glsl`). That takes no pass, no texture, no more rays and nothing from the frame before, so nothing can smear. Vibrancy's setting for it is still called `shadows.smooth_rays`, and is on while either of the two is.

For the first, the rays of the four start apart on the surface. Around the place the pixel asks about, up to three quarters of a texel from it, which is the centre of its texel where shadows are locked to texels: then a whole texel has one shade, and the edge fades in steps. Or, with Blur and texels at "Texels, then blur", at the centres of the four texels around the pixel, each counting by how close it is, which is the locked shadow blurred smoothly. For the second, the rays to a lamp go to four parts of it, 0.07 blocks from its middle, about a torch's flame, so an edge is the softer the further the shadow is cast. The four places are the same for every pixel and evenly spread both ways. Turned at random for each texel, as they are with more rays, they left specks along the edge.

Where a face ends, some of the four lie past it, and a start beside a pixel can be past it too, maybe inside of a wall. Those rays start at the edge of the face instead. Leaving them out drew short dashes along the lines between blocks.

Lamps that are drawn together (`lamps_together_surface.glsl`) share as well: the rays to all lamps of a pixel start in the same place, and the four share what the shadows leave of the light of all of them. The sun and moon share on terrain that nothing is cut out of (`lite_start_square` in `litelights:shadow.glsl`), with the plain softening only: how far a shadow of theirs is cast isn't known without a longer ray.

Rays Only at Shadow Edges asks a shadow map first, which only tells that a point is near an edge within two of its texels. So for a single ray the lamp counts as smaller the closer to it something is, and an edge is never softer than the map can tell. With more rays one look at the map isn't enough: something beside the way to the lamp can cover a part of it. `shadowFromMap` looks up 32 places around that way (64 for sizes above 0.2), close together near the middle and further apart outside, and sends rays unless all of them agree. Something very thin near a large lamp can fall between them. Until 2.0.0-alpha.4.1 a single ray had 16 such lookups too, with Smooth ray traced edges, which was most of what that row cost.

## Game internals used

No Sodium class is patched, and nothing in `rt/` calls Sodium. All mixins are in `vibrancy_rt.mixins.json`.

| Class and member | Use | How |
|---|---|---|
| `VulkanFeatureSets.optionalFeatureSets()` | Add the feature set | `VulkanFeatureSetsMixin` in Headroom, return value |
| `FrontendGpuDevice.backend` | Reach the Vulkan device | `FrontendGpuDeviceAccessor` in Headroom |
| `VulkanDevice.enabledFeatures` | See if the set was enabled | `VulkanDeviceAccessor` in Headroom |
| `LevelExtractor.setBlockDirty(BlockPos, BlockState, BlockState)`, at its call of `setBlocksDirty(IIIIII)` | Block changes that look different | `LevelExtractorMixin` |
| `FeatureSet`, `VulkanFeature`, `VulkanPNextStruct`, `VulkanUtils.enumerateExtensions` | Describe the feature set, name what is missing | Called |
| `VulkanDevice.vkDevice()`, `createCommandEncoder()` | Vulkan handles | Called |
| `VulkanCommandEncoder.allocateAndBeginTransientCommandBuffer`, `execute`, `queueForDestroy` | Builds and release | Called |
| `SectionCompiler.compile`, `RenderRegionCache.createRegion`, `SectionBufferBuilderPack` | Meshing | Called |
| `MeshData` in the terrain vertex format, `ChunkSectionLayer` | Decoded in `SectionMesh` | Called |
| `ModelManager.getBlockStateModelSet`, `getFluidStateModelSet`, `Minecraft.getBlockColors` | Models, and noticing that they were replaced | Called |

Check first after a game update: the terrain vertex format (`SectionMesh.decode`), then `setBlockDirty`. All four mixins are required, so a missing target stops the game at start with a clear message.

## Measured

Conditions: RX 9070 XT, Vulkan, 1920x1080, Xvfb, render distance 8, sky light off, no other game or build running. Before is commit `745034cb`. The two builds ran in turns in one session, each with several rounds of about 3 seconds a row (`bench-before-c`, `bench-after-c`, `bench-before-d`, `bench-after-d`).

Time the graphics card needs for the main render pass, mean of all rounds with the range. Without block light it is 0.05 ms.

| | Three lights close up | 81 overlapping lights |
|---|---|---|
| Shadow maps, before | 0.227 ms (0.226 to 0.227) | 1.138 ms (1.130 to 1.144) |
| Shadow maps, after | 0.227 ms (0.226 to 0.228) | 1.092 ms (0.979 to 1.146) |
| Ray tracing, before | 0.938 ms (0.923 to 0.947) | 2.385 ms (2.343 to 2.428) |
| After, all lights and a ray for every pixel | 0.837 ms (0.672 to 0.964) | 1.851 ms (1.734 to 1.959) |
| After, 32 lights and 48 blocks, a ray for every pixel | 0.829 ms (0.670 to 0.960) | 1.593 ms (1.381 to 1.737) |
| After, all lights, rays only at edges | 0.373 ms (0.372 to 0.374) | 1.477 ms (1.143 to 1.706) |
| **After, defaults** (32 lights, 48 blocks, only edges) | **0.373 ms** (0.372 to 0.374) | **1.277 ms** (1.062 to 1.517) |
| After, low (8 lights, 24 blocks, only edges) | 0.373 ms (0.372 to 0.374) | 1.105 ms (0.968 to 1.296) |

Average time of a whole frame in the same runs:

| | Three lights close up | 81 overlapping lights |
|---|---|---|
| Shadow maps, after | 2.21 ms (2.11 to 2.41) | 3.16 ms (2.74 to 3.37) |
| Ray tracing, before | 2.92 ms (2.83 to 3.08) | 4.54 ms (4.47 to 4.62) |
| After, defaults | 2.29 ms (2.24 to 2.35) | 3.27 ms (2.86 to 3.69) |
| After, low | 2.30 ms (2.24 to 2.34) | 3.06 ms (2.73 to 3.49) |

**The wide ranges with 81 lights are two states, not noise.** After some minutes in one run the card draws the same scene faster, and mostly stays that way. Why is not known. It is not the build: with more rounds the old one does it too (`bench-before-long`). Compared within one state, with the earlier runs of the same builds (`bench-before-a`, `-b`, `bench-after-a`, `-b`) included:

| 81 lights | Slower state | Faster state |
|---|---|---|
| Shadow maps | 1.14 ms | 0.83 to 1.01 ms |
| Ray tracing, before | 2.34 to 2.65 ms | 2.33 to 2.37 ms |
| Ray tracing, defaults | 1.42 to 1.52 ms | 1.03 to 1.15 ms |

So with defaults ray tracing costs about 0.15 ms more than shadow maps with three lights, 0.71 ms before. With 81 lights it is 0.1 to 0.4 ms more, 1.2 to 1.5 ms before. The lights stand still in these scenes, which suits shadow maps: they are drawn once and then reused. Many block changes near lights were not measured.

**Each step on its own**, all lights ray traced, GPU time with three lights. The 81 lights were too uneven between runs to tell single steps apart.

| Step | Three lights |
|---|---|
| Before | 0.93 ms |
| Rays only where the shadow map leaves doubt | 0.571 ms |
| Simpler comparison, and no rays along the seams of the six faces | 0.494 ms |
| Ray ends behind the closest thing in the map | 0.437 ms |
| Solid faces joined | 0.421 ms |
| No rays for light under 3 of 255 | 0.376 ms |

**Memory** of the structures after compaction:

| Scene | Before | After |
|---|---|---|
| Three lights | 6,516 quads, 374 KB, and 127 KB for shading | 196 quads, 19 KB, and less than 1 KB |
| 32 of the 81 lights | 11,948 quads, 728 KB, and 233 KB | 845 quads, 63 KB, and 3 KB |

- These scenes are flat. Hills, trees and grass have fewer faces that can be joined. In generated land a section took 47 to 97 KB before, and has not been measured again. The limit of 1024 sections meant 50 to 130 MB then, and means less now.
- Shadow maps are kept as without ray tracing, about 0.5 MB a light and twice that with coloured glass or water near it. They need no extra redraws. With "Rays Only at Shadow Edges" off, ray traced lights have none.
- Before the change, use was the same after moving 400, 800, 1200 and 1600 blocks, and 213 KB remained without lights.
- Meshing took 0.5 to 9 ms per section on the background thread.

### How much the picture changes

Pictures with rays only at edges against a ray for every pixel, at four times the light strength and 854x480 (`fz-rt`, `q5-terrain`). Counted are pixels that differ by more than 8 of 255.

| Scene | Pixels | Largest difference |
|---|---|---|
| Blocks, glass, plants, the Nether and the End | 0 to 56 | 57, at shadow edges |
| Leaves with fast graphics | 122 | 27 |
| Water and a lake | 332 and 688 | 30, mostly the animated water |
| Field of grass on generated land | 454, which is 0.11 % | 71 |

Flames and smoke of torches move between two pictures and differ by up to 253, which says nothing about shadows. The worst places were looked at to make sure that this is all they are.

Shadow maps differ from rays in thousands of pixels in the same scenes, by up to 255.

### Compared with shadow maps

Pictures of the same scene with both providers, at four times the light strength, differ by 0.3 to 2.5 of 255 on average. The visible differences:

- Edges of shadows, most of all of grass and leaves.
- Shadow maps show a dotted line at the foot of walls. Ray tracing does not.
- Water was brighter with the separate rule used at that time. With the shared rule, see the merged results in [the change record](changes/hardware-ray-tracing.md#tests).
- Light through two panes of glass has both colours. Shadow maps have one.
- Tinted light is up to about 8 of 255 lighter with ray tracing. The cause is not known.

### Tried and not kept

GPU time of the main pass, three lights and 81 lights, all of them ray traced.

| Idea | Result |
|---|---|
| 2x2 texels instead of 4x4 when looking at the shadow map | Hardly cheaper, and 1887 instead of 419 differing pixels in a field of grass |
| 2x2 texels only for faint light | 0.377 and 1.70 ms against 0.376 and 1.63. No gain |
| One structure for 2x2x2 sections | 3 % faster with three lights, no gain with 81. Every block change would rebuild eight times as much |
| Separate structures or masks for leaves and grass | Not built. Treating every quad as solid, which is more than this could ever save, only gained 0.04 ms with three lights |
| Other build flags | Both levels already prefer fast tracing, and sections were already compacted |

## Lights that move

`dynamic/DynamicLight` is a block light that follows an entity, see `dynamic-light-shadows` in `docs/DECISIONS.md` of the project. It gets rays, maps, penumbras and entity shadows as any other, and only its last step differs: `dynamic_light/render` multiplies what is on screen instead of adding to it.

- Rays start where the light is in this frame. Sections are chosen a few blocks ahead of it (`LOOKAHEAD`), so they are there before it is.
- Its shadow map belongs to one place. In a frame in which it moved it is drawn again, for as many as `lights.moving_redraws` says; the others keep the place and the map of a frame before, both together, so a shadow can be late but never torn.
- What is around it is collected with a margin of a block, and again when it left that.

## Keeping traced shadows

Upstream's 4.3.8 by The Typhothanian traced its rays in software and kept the result per light. A design like that was worked out for hardware rays, and not built.

**How 4.3.8 does it.** Each light has a mesh of the faces it reaches, and each face a rectangle of a small texture, one texel per texel of the block's texture. A block change makes the mesh again in the background and traces every texel once, against every quad of the light. Drawing then only reads that texture. Entities have a second texture, traced every frame.

**How it would look here.**

| Part | Design |
|---|---|
| Data | A page of 16x16 texels per lit block face, in one shared RGBA8 atlas. Colour is the light let through. A table per light goes from block position and face to a page |
| Finding the page | Sodium's vertices have no room for it. The shader would look up the table with position and normal, which needs a buffer texture or an address as with the structure |
| Tracing | A pass over the new pages with the ray query of today, 256 rays a face |
| Memory | 1 KB a face. A light of radius 15 on open flat ground reaches about 700 faces, so 0.7 MB. Rooms, caves and hills have several times that. A shadow map takes 0.5 MB |
| When it is thrown away | A block change in reach of the light, a section meshed again, a light moved or removed, new block models or textures, a new origin of the structure |
| What a change costs | All faces of every light that reaches the changed block, since its shadow can fall on any of them. 700 faces are 180,000 rays a light, times all overlapping lights |
| Not covered | Entities, water, grass and everything else that is not a whole block face. These still need today's rays. Packs above 16 texels a block need larger pages, four times the memory at 32 |

**What it could save.** Only the part that rays cost on top of shadow maps, since the surface still has to be drawn for every light and the lookup in the table costs about as much as one in a shadow map. With default settings that is about 0.15 ms with three lights and 0.1 to 0.4 ms with 81.

**Why not.** Rays were so slow in software that keeping them was the only way. Now only shadow edges cost a ray. The cache would add a second way of drawing, more memory and a peak whenever a block changes, for a gain that is at best the small difference left. Drawing all lights of a section in one pass would save more, and shadow maps would gain from it too.

## Validation layer

The Khronos layer was run with core and synchronisation checks (`rt-valid`). It reported nothing. The run covers twenty switches of the setting, a resource reload, the leaves setting, the Nether and the End, travel, the edge of the loaded chunks, leaving and joining a world, and a forced failure with recovery.

- It leaves out the game's improved transparency mode. The layer rejects a render pass of the game itself there (`LevelRenderer.executeOit`, VUID-VkRenderPassCreateInfo2-None-10916) and the game then crashes. Without the layer the mode works with ray tracing.
- The layer does not see everything a shader reads through an address. No message is not proof for those reads.
- In the prototype, removing the barriers on purpose made it report hazards, so the synchronisation checks do work on this kind of code.

## Costs kept down

- **Only sections near lights** are meshed and kept. Memory follows lit places, not render distance.
- **Compaction** saves 60 to 75 % of the structures for one copy per section.
- **Only changed sections are rebuilt.** The hook is not reached by changes of light level. Changes to a block at a section's edge include the neighbour.
- **Limits per frame:** 8 meshes waiting for each thread, and builds of up to 24,000 triangles together or 32 sections, always one at least. What a build costs goes by its triangles, and sections have from two to thousands. Changed sections come first, then those nearest to a light.
- **No smooth lighting while meshing.** It is the slowest part and only changes vertex colours.
- **Unused sections stay for 10 seconds,** so stepping back is free. Scratch memory goes after 5 seconds without a build.
- **Rebuild, not refit.** Block changes add and remove quads, which a refit cannot do.
- **Few rays:** none for faces turned away, beyond the light's radius, on transparent texels, for light too faint to store or already stopped by an entity, and since the map is looked at first, none away from shadow edges.
- **Cheap rays:** solid faces end them in hardware, faces turned away from the light are skipped, and both levels of the structure are built for fast tracing.
- **Few pixels:** a light is only drawn on its rectangle of the screen and on the sections it reaches.

Not built:

| Idea | State |
|---|---|
| Light lists per screen tile | No longer applies. The prototype went through all lights for every pixel of the screen. The mod draws each light only on its own rectangle of the screen and its own sections |
| Tracing on change and keeping the result | Worked out, not built. See [Keeping traced shadows](#keeping-traced-shadows) |
| All lights of a section in one pass | Would save drawing the surface once per light, for both providers. Needs the shadow maps in one array and a list of lights per section. It is the largest cost left with many lights, and a rework of the renderer |
| Half resolution shadows with a depth-aware upscale | Would soften texel edges. Only as an option |
| Sky light | Still uses its shadow map. With ray traced global illumination everything near the camera is in the structure, but not what casts long shadows from far away |

## Differences from the prototype

| Prototype | Now |
|---|---|
| Full screen pass between solid and translucent terrain. Split the game's main pass through mixins into `GameRenderer`, `LevelRenderer.lambda$addMainPass$0` and `FrontendRenderPass` | Uses the mod's light drawing inside the game's pass. Those three mixins are gone |
| Found the visible surface with a very short ray around the depth buffer's point | The terrain itself is redrawn, so position, normal and texture are exact |
| Thin line of misread pixels where geometry meets, visible in the normals view | Gone together with that lookup |
| Entities lit in flat grey, without shadows | Lit and shadowed like with shadow maps |
| Assumed 16 pixels per block | Same texel alignment as the shadow maps |
| Water as strong as stained glass | The rule of the shadow maps, a quarter of that |
| Lights beyond the limit were dropped | They use shadow maps |

## Platform risks

Only the first row has been tested. The rest is an expectation and needs real machines. The code looks at extensions, features and limits, never at the vendor or the operating system.

| Platform | Expectation |
|---|---|
| Linux, AMD RDNA 4, RADV | Works |
| Linux, other AMD, Nvidia, Intel Arc | Should work where the driver offers ray queries. RDNA 2 will be slower, most of all with leaves and glass |
| Windows, AMD RX 6000 and newer | Same extensions. AMD's own driver has a different shader compiler, which is the main risk |
| Windows, Nvidia RTX and Intel Arc | As above |
| Nvidia GTX 10 and 16 | Some drivers offer the extensions without the hardware. Detection may say yes on a card that is far too slow. This is one reason for being off by default |
| Integrated GPUs with ray queries | Supported on paper. Expect it to be too slow for many lights |
| Steam Deck and similar | As above |
| macOS (MoltenVK) | Plan on no ray queries, so shadow maps |
| OpenGL, any system | The whole mod is off, see [changes/vulkan-only.md](changes/vulkan-only.md) |

A driver that crashes or hangs cannot be caught. If it does so as the game starts, the next start [leaves ray tracing out](#when-a-driver-crashes-over-it). If it does so once rays are used, set `lighting.mode` to `"realtime"` in `config/lightwork.json`, or start with `-Dvibrancy.rt.disable=true`.

## Repeating the runs

Build with `./gradlew build clientqaJar`, then run `qa/run_client.py <label> <scenario>`. Results go to `qa/runs/<label>/`, which Git ignores. Add `--setting rayTracing.enabled=true` to have it on from the start. Only `rt-live` goes without.

| Scenario | Purpose |
|---|---|
| `rt` | Everything in this document except frame times. `--validation --layer-path DIR --prop skipImprovedTransparency=true` for the validation layer |
| `rt-terrain` | Generated land in several places |
| `rt-bench` | Frame times. Add `--size 1920x1080 --distance 8 --max-fps 260`. `--prop rounds=N` sets the rounds, `--prop budget=NAME` picks one set of limits |
| `rt-budget` | The limits for ray traced lights, and changing from one side to the other |
| `rt-plants` | Grass and flowers |
| `rt-live` | Lamps, the sun, mobs, sunbeams and bounced light, each turned on and off twice in a game that was started without any of them, with what is on the graphics card and how much is drawn after each. Add `--headroom 'profiler.enabled="on"' --jvm-prop litelights.debug.shaderSeconds=10`. It leaves `states/STATE/lightwork.json`; a run with that as `--config-file` and `--prop started=STATE` takes the picture to compare with |
| `rt-everywhere` | "Fully ray traced sun and moon": no shadow map in any frame, the shadow of something 90 blocks away, lamps and mobs, water, the Nether and the End, the end of the reach, and that maps and picture come back. Add `--distance 12 --heap 4G --headroom 'profiler.enabled="on"' --jvm-prop litelights.debug.shaderSeconds=10` |
| `rt-everywhere-land` | Five views of generated land without and with it, with memory and cost. Same options, and `--size 1280x720` |
| `rt-left-out` | A start after one that crashed. Add a `lightwork-ray-tracing-start.json` that says so as `--config-file`, and `--prop givenUp=true` after two |
| `ambient-traced` | Global illumination with rays: pictures, stability, changes, failure. Add `--setting globalIllumination.mode='"ray_traced"'`. Without it, it checks the fallback |
| `ambient-traced-bench`, `ambient-traced-terrain` | What that costs, in built scenes and in generated land |
| `ambient-settle`, `ambient-settle-terrain` | How many frames it takes until traced light is finished, from nothing and after a change. Fails above a limit |
| `ambient-rays` | Pictures with the least, the usual and the most rays and bounces, and changing them while light is worked out |
| `rt-rejected` | A driver that rejects only the entity shader with rays: everything falls back to shadow maps. Add `--pack qa/broken_entity_rays` |
| `rt-mobs` | Shadows of mobs from rays next to those from shadow maps, for each kind of model and a crowd of 60: walking, dying, hidden, more lights than rays may have, another dimension, another world. With `--jvm-prop vibrancy.rt.mostMobTriangles=600` the crowd can't be built at once |
| `rt-soft` | Soft shadows with several numbers of rays and sizes, with rays only at edges and everywhere |
| `rt-bounces` | Notes how bright Global Illumination makes a white room with each number of bounces, On next to Ray Traced, and a post in the shade of leaves above different ground. Checks nothing |
| `timing` | Processor and graphics card time side by side for the main settings, with a recording of what the processor does. Start it with `qa/timing.sh <label>`, which writes `timing.md` and `profile.md` |
| `rt-unavailable` | Fallback. With `--jvm-prop vibrancy.rt.simulateMissing=true` |
