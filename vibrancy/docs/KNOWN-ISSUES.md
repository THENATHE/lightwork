# Known issues

What is known to be wrong or missing in 0.3.0+26.4. The rewrite in Java changed nothing here, 0.2.0 has the same issues. Faults that were fixed are in the records under `changes/`.

## Together with LiteLights

- **Some lights of LambDynamicLights have no shadows, and don't show on terrain with Smooth vanilla light.** Known are the lights of entities, with what they hold, wear and frame, of glowing ones, and of lit TNT as bright as the other mod draws it. Those of particles, of beams (guardians, beacons, end gateways) and what other mods add through its API in ways of their own are not, as nothing says where they are.
- **Water, glass and the like stay lit** where a held light has a shadow, unless "Held lights shine like lamps" is on.
- **With "Held lights shine like lamps" some lights are gone,** as LambDynamicLights' own have to be switched off for it: those of beams (guardians, beacons, end gateways), fireflies and the warden's boom, and what other mods add in ways of their own. At most 16 lights are drawn, the nearest and brightest. A mob, chest or sign is as bright all over as the way to its middle allows. Far terrain gets none of this light.
- **At most six lights in one spot can keep someone out of their rays.** Lights that can't reach each other's carriers don't count against each other. In a burning crowd, the rest of the burning mobs, glowing items and the like have shadow maps for the mobs around them, also with ray traced mobs.
- **Another mod's terrain shader** still turns Smooth vanilla light and Global Illumination off. The log says so once, and the config screen shows both as unavailable, with the reason. The mod only learns about the other shader once terrain was drawn, so in the config screen opened from the title screen both can still be chosen.
- **Far land has no Shiny surfaces.** Far water and ice reflect as near water does. Ground, leaves and buildings in far terrain don't, which can be seen on smooth blocks at a very short render distance.
- **With "Lite's shade underneath" the sun has two shadows.** That choice is for players who had both mods' suns on: Realtime light on top of Lite's shade, each with shadows of its own. Without it a Realtime sun has one shadow for everything. Lit ground is brighter than in Lite either way, by about 20 of 255 in the morning.

## Everywhere

- **Vulkan is required.** As a part of Lightwork the mod runs on the game's Vulkan backend only. On OpenGL all of it is off and the game looks as it does without the mod. A toast, the log and the settings screen say so, and settings are kept. Choose Prefer Vulkan under Video Settings > Graphics API. The separate mod, up to 0.3.1, ran on both. See [changes/vulkan-only.md](changes/vulkan-only.md).
- Turning Global Illumination off while Smooth vanilla light stays on can leave the smooth light very slightly different for a moment (3 of 255 in one of several test runs). Not reproduced on demand.
- With the validation layer on and improved transparency in use, the game stops in a render pass of its own. This only concerns development.
- `uk_ua.json` has 13 of 111 texts. The rest are shown in English.
- Only tried on Linux, with Vulkan on a Radeon RX 9070 XT with Mesa.
