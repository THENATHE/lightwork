# Timings of 2.0.0-alpha.4

Measured on 2026-12-25 and published with 2.0.0-alpha.4.1, which is the same mod.

Taken on the released jar of the fourth alpha (sha256 `ab62d1ab…`), one run at a time with nothing else running. RX 9070 XT, Ryzen 7 5800X3D, 1920x1080, render distance 12 unless a row says otherwise, far terrain off unless it is what is measured. Milliseconds a frame for the client and milliseconds a tick for the server; "=" marks a difference that the noise covers. Every table switches its columns in turns within one game, and the percentage is the difference from the first column. 28 runs, 5 hours. The runs are made by the project's timing harness, which is not part of the public source.

Numbers of different games differ by a few percent whatever is in them. Compare within a table, and treat a comparison with an older section as rough.

### Realtime against Lite

"Realtime" is the default, which glides between two kept maps. The others redraw one map 20 or 60 times a second or in every frame (the row Shadow updates). Standing still, with the sun moving, and with the camera turning as well.

At the shadow detail Sharp, the default:

| Place | Lite | Realtime | 20 a second | 60 a second | every frame |
| --- | --- | --- | --- | --- | --- |
| open still | 1.274 | 1.328, +4.2 % | 1.329, +4.3 % | 1.325, +4.0 % | 1.336, +4.9 % |
| open sun | 1.289 | 1.402, +8.8 % | 1.372, +6.4 % | 1.419, +10.1 % | 1.739, +34.9 % |
| open sun and turning | 1.319 | 1.423, +7.9 % | 1.392, +5.6 % | 1.439, +9.1 % | 1.778, +34.8 % |
| forest still | 1.281 | 1.353, +5.6 % | 1.352, +5.6 % | 1.353, +5.6 % | 1.355, +5.8 % |
| forest sun | 1.292 | 1.418, +9.7 % | 1.375, +6.4 % | 1.399, +8.2 % | 1.595, +23.4 % |
| forest sun and turning | 1.371 | 1.502, +9.6 % | 1.454, +6.1 % | 1.482, +8.1 % | 1.699, +24.0 % |
| village still | 1.380 | 1.427, +3.4 % | 1.430, +3.6 % | 1.436, +4.0 % | 1.432, +3.7 % |
| village sun | 1.382 | 1.469, +6.3 % | 1.447, +4.7 % | 1.484, +7.4 % | 1.693, +22.5 % |
| village sun and turning | 1.284 | 1.371, +6.8 % | 1.348, +5.0 % | 1.378, +7.4 % | 1.630, +27.0 % |

At Sharpest:

| Place | Lite | Realtime | 20 a second | 60 a second | every frame |
| --- | --- | --- | --- | --- | --- |
| open still | 1.278 | 1.334, +4.4 % | 1.333, +4.4 % | 1.334, +4.4 % | 1.326, +3.8 % |
| open sun | 1.289 | 1.410, +9.4 % | 1.384, +7.3 % | 1.456, +12.9 % | 1.937, +50.2 % |
| open sun and turning | 1.320 | 1.432, +8.5 % | 1.408, +6.7 % | 1.482, +12.3 % | 1.979, +49.9 % |
| forest still | 1.283 | 1.357, +5.8 % | 1.357, +5.8 % | 1.357, +5.8 % | 1.357, +5.8 % |
| forest sun | 1.293 | 1.422, +10.0 % | 1.383, +7.0 % | 1.423, +10.0 % | 1.716, +32.7 % |
| forest sun and turning | 1.372 | 1.509, +10.0 % | 1.465, +6.8 % | 1.508, +9.9 % | 1.832, +33.5 % |
| village still | 1.389 | 1.436, +3.4 % | 1.435, +3.3 % | 1.441, +3.7 % | 1.446, +4.1 % |
| village sun | 1.392 | 1.483, +6.6 % | 1.466, +5.3 % | 1.525, +9.6 % | 1.852, +33.0 % |
| village sun and turning | 1.290 | 1.385, +7.4 % | 1.365, +5.8 % | 1.417, +9.8 % | 1.795, +39.2 % |

Flying eight blocks a second with the sun moving, at Sharp, three flights over the same land for each (their mean; Lite's first flight at each place is left out, as it is the first over that land and loads it):

| Place | Lite | Realtime | 20 a second | 60 a second | every frame |
| --- | --- | --- | --- | --- | --- |
| open | 1.291 | 1.390, +7.7 % | 1.373, +6.4 % | 1.425, +10.4 % | 1.754, +35.9 % |
| forest | 1.402 | 1.510, +7.7 % | 1.492, +6.4 % | 1.517, +8.2 % | 1.715, +22.3 % |
| village | 1.501 | 1.577, +5.1 % | 1.569, +4.5 % | 1.614, +7.5 % | 1.822, +21.4 % |

- **Realtime takes 3 to 10 % longer than Lite,** where the alpha 3 round measured 16 to 25 % for the old Realtime and 5 to 13 % for the new one mid-pass.
- **20 a second is the cheapest Realtime** while the sun moves (5 to 7 %), a little under Gliding. 60 a second costs about what Gliding does. Every frame costs 22 to 50 %, and more the sharper the map.
- **Lite itself is slower than in the mid-pass run** of the same plan: 1.27 against 1.21 in open land, 1.28 against 1.19 in the forest and 1.38 against 1.12 in the village. These are different games, so a few percent of that is noise, but the village is not. The three new defaults that could explain it were switched within one game (below) and none of them costs anything. The cause is not found.

### The new defaults of the fourth alpha

In Lite, each new default against what there was before:

| Place | Mob shadows 64 / 24 blocks | Smooth gradients on / off | Pixel-locked shadows on / off |
| --- | --- | --- | --- |
| village | 1.397 / 1.394 = | 1.395 / 1.403 = | 1.400 / 1.410 = |
| open | 1.374 / 1.343 = | 1.343 / 1.336 = | 1.341 / 1.342 = |
| forest | 1.337 / 1.332 = | 1.337 / 1.332 = | 1.336 / 1.340 = |
| lamps | 1.503 / 1.498 = | 1.499 / 1.495 = | 1.500 / 1.499 = |

None of the three can be measured. There are few mobs at these places; among 300 of them their shadows cost a quarter of the frame (under "Shadows").

**Smooth ray traced edges** is the one new default with a price. In Ray Traced, on against off: 3.238 against 1.982 at night in the village street (off is 39 % shorter) and 3.329 against 2.637 before 81 torches (21 % shorter). It is most of what Ray Traced costs over Lite among lamps.

### Lighting modes

Started from the old file of Vibrancy, which brings shadows as far as 256 blocks and even shading on mobs along.

| Place | Vanilla | Lite | Realtime | Ray Traced |
| --- | --- | --- | --- | --- |
| open | 0.947 | 1.290, +36.3 % | 1.363, +44.0 % | 1.360, +43.6 % |
| forest | 0.942 | 1.287, +36.7 % | 1.370, +45.5 % | 1.373, +45.7 % |
| street, night | 1.362 | 1.411, +3.6 % | 1.452, +6.6 % | 3.255, +138.9 % |
| cave | 1.147 | 1.170, +2.0 % = | 1.193, +4.0 % | 2.233, +94.7 % |
| nether | 0.406 | 0.406 = | 0.408 = | 0.406 = |
| lamps, night | 1.430 | 1.462, +2.3 % = | 1.495, +4.6 % | 3.340, +133.6 % |
| crowd | 1.901 | 1.959, +3.1 % | 1.969, +3.6 % | 2.902, +52.7 % |

Ray Traced costs about what Realtime does by day, when its sun comes from the same map, and two to two and a half times a frame of Lite wherever lamps are traced. In the table of the first alpha it was 1.49 in the street and 2.03 before the torches. Smooth ray traced edges, new in this alpha and on by default, accounts for most of the difference (above). The review of the fourth alpha also found that Ray Traced shades lamps that have a shadow map twice; that is not repaired yet.

### Reflections

The three kinds over a lake by day and beside a pool in the village street at night. "Water and ice only" has Reflections on smooth blocks off.

In Lite:

| Place | Current | Screen-space | Screen-space, water and ice only | Ray Traced | Ray Traced, water and ice only |
| --- | --- | --- | --- | --- | --- |
| lake still | 1.303 | 2.493, +91.4 % | 1.956, +50.2 % | 3.665, +181.3 % | 2.547, +95.5 % |
| lake turning | 1.424 | 2.507, +76.0 % | 2.170, +52.4 % | 3.593, +152.3 % | 2.841, +99.5 % |
| street still | 1.420 | 1.611, +13.5 % | 1.547, +8.9 % | 1.749, +23.2 % | 1.581, +11.3 % |
| street turning | 1.054 | 1.370, +30.0 % | 1.333, +26.4 % | 1.574, +49.3 % | 1.437, +36.3 % |

With the lighting in Ray Traced:

| Place | Current | Screen-space | Screen-space, water and ice only | Ray Traced | Ray Traced, water and ice only |
| --- | --- | --- | --- | --- | --- |
| lake still | 1.364 | 2.575, +88.8 % | 2.022, +48.2 % | 3.749, +174.8 % | 2.631, +92.8 % |
| lake turning | 1.495 | 2.596, +73.6 % | 2.248, +50.3 % | 3.701, +147.6 % | 2.937, +96.4 % |
| street still | 3.241 | 3.435, +6.0 % | 3.368, +3.9 % | 3.589, +10.8 % | 3.412, +5.3 % |
| street turning | 1.542 | 1.903, +23.4 % | 1.866, +21.0 % | 2.168, +40.6 % | 2.019, +30.9 % |

- **Over a lake that fills the view,** Screen-space reflections add 1.1 to 1.2 ms and Ray Traced ones 2.2 to 2.4 ms. That is the most they cost.
- **Reflections on smooth blocks** is nearly half of that: off, Screen-space adds 0.65 to 0.75 ms and Ray Traced 1.2 to 1.4 ms over the lake.
- **In a street with one pool** they add 0.2 to 0.3 ms (Screen-space) and 0.3 to 0.5 ms (Ray Traced). The review's finding that the new kinds work on the whole screen also where nothing reflects is part of this, and is not repaired yet.
- The lighting mode makes no difference to what reflections cost.
- Video memory read 1,292 MB at the end of the run in Lite and 1,323 MB in Ray Traced; the heap 542 MB.

### Shadows

In Lite. Detail of the sun's map, sunbeam quality, the two quick ways for sunbeams, sunbeams as a whole, shadows of mobs, and far shadows.

| Setting | open | forest | crowd |
| --- | --- | --- | --- |
| Detail: Sharp | 1.338 | 1.324 | 1.979 |
| Fastest | 1.315 = | 1.299 = | 2.001 = |
| Fast | 1.326 = | 1.319 = | 1.978 = |
| Sharpest | 1.340 = | 1.332 = | 1.943 = |
| Ultra | 1.359 = | 1.356 = | 1.957 = |
| Sunbeam quality: Medium | 1.336 | 1.323 | 1.950 |
| Low | 1.293, -3.2 % | 1.284 = | 1.943 = |
| High | 1.477, +10.5 % | 1.457, +10.1 % | 1.944 = |
| Ultra | 1.548, +15.8 % | 1.532, +15.8 % | 1.979 = |
| Quick sunbeams: off | 1.323 | 1.320 | 1.932 |
| edges | 1.283, -3.1 % | 1.281 = | 1.935 = |
| both | 1.276, -3.6 % | 1.272, -3.6 % | 1.942 = |
| Sunbeams: on | 1.327 | 1.324 | 1.938 |
| off | 1.055, -20.5 % | 1.080, -18.5 % | 1.926 = |
| Shadows of mobs: all | 1.327 | 1.319 | 1.941 |
| off | 1.312 = | 1.277, -3.2 % | 1.425, -26.6 % |
| Far shadows: Advanced | 1.328 | 1.318 | 1.960 |
| Screen-space | 1.324 = | 1.319 = | 1.978 = |
| off | 1.279, -3.7 % | 1.276, -3.2 % | 1.962 = |

The detail of a kept map costs nothing that can be measured. Sunbeams are a fifth of a frame in daylight. Among 300 mobs their shadows are a quarter of the frame.

**When the kept map is redrawn** (Lite, time standing still): every 0.5 degrees of the sun 1.354 in open land and 1.337 in the forest; every 0.05 degrees, every 5 degrees, every 2 seconds and every 0.1 second all lie within 2 % of that, which the noise covers. With time standing still the sun does not turn, so only the two rows by seconds redraw anything here.

**Ray traced sun** (Ray Traced mode):

| Place | Every pixel | At edges | Soft, every pixel | Soft, at edges | From the map |
| --- | --- | --- | --- | --- | --- |
| open | 1.888 | 1.867 = | 6.812 | 6.334, -7.0 % | 1.342 |
| forest | 2.446 | 2.408 = | 15.952 | 14.605, -8.4 % | 1.363 |

A ray traced sun with hard edges adds 0.5 to 1.1 ms over the map. Soft edges cost 5 to 14 ms more. Rays only at shadow edges save 7 to 8 % of a frame with soft edges (11 to 14 % of the graphics card's time was measured in the alpha 3 round beside other games) and nothing without.

**Sunbeam quality at 3000** (Ray Traced mode): none 1.077, Medium 1.292 (+20 %), Ultra 1.508 (+40 %), Ray traced 1.498 (+39 %) in open land; 1.124, 1.335, 1.535 and 1.564 in the forest. **Lamp shafts** before the 81 torches: 3.346 off, 3.644 on (+9 %).

### Lamps

Lite. All lamps in one go (`lights.together`) and hidden lamps left out (`lights.skip_hidden`):

| Place | both (default) | only the one go | only hidden left out | neither |
| --- | --- | --- | --- | --- |
| cave | 1.194 | 1.342, +12.4 % | 1.416, +18.6 % | 2.348, +96.7 % |
| lamps | 1.499 | 1.523 = | 2.979, +98.8 % | 2.997, +100.0 % |
| crowd | 2.049 | 2.076 = | 2.834, +38.3 % | 2.881, +40.6 % |

All lamps in one go by itself, on against off: 1.522 against 2.959 before the torches, 1.200 against 1.448 in the cave, 3.038 against 4.937 among 300 armour stands and 2.089 against 2.900 in the crowd.

**Lamps cost more than in the second alpha.** The same table then read 0.811 in the cave, 0.925 before the torches and 1.893 in the crowd at the defaults; now 1.194, 1.499 and 2.049. The two optimizations save as much as before or more, so it is the lamps themselves. Their shadows were repaired in the third and fourth alphas (in the fourth they leave some light as the sun's do, follow the pack's pixels and darken faces turned from the lamp). Which change costs it was not measured.

### Mobs

Among 300 mobs by lamplight ("crowd") and 300 armour stands ("stands"), within one game:

| Row, on against off | crowd Vanilla | crowd Lite | crowd Realtime | stands Vanilla | stands Lite | stands Realtime |
| --- | --- | --- | --- | --- | --- | --- |
| Shared model geometry | 2.107 / 2.738, +30.0 % | 2.071 / 2.720, +31.3 % | 2.079 / 2.726, +31.1 % | 2.881 / 3.657, +26.9 % | 2.975 / 3.712, +24.8 % | 2.995 / 3.619, +20.9 % |
| Instancing | 1.879 / 2.052, +9.2 % | 1.848 / 2.050, +10.9 % | 1.923 / 2.027, +5.4 % | 2.894 / 2.899 = | 2.989 / 2.983 = | 3.020 / 3.023 = |
| Tiny layers | = | = | = | = | = | = |
| Empty sign lines | = | = | = | = | = | = |

Instancing was measured within one game for the first time: 5 to 11 % among mobs, nothing among armour stands.

In the crowd: **Far mobs move in steps** on 2.285, off 2.157 (within the noise, and again with a crowd that walks: 2.189 and 2.153), so no gain is shown. **Mobs left out:** off 2.040, Low 1.944 (-4.7 %), High 2.027 (=). **Shadows of mobs:** all 1.939, sun and moon only 1.503 (-22.5 %), torches only 1.900 (=), off 1.459 (-24.7 %). In this crowd it is the shadows that lamps give the mobs that cost, which "sun and moon only" leaves out.

### Mesh terrain

Sodium and mesh terrain in turns within one game. (Mesh shader terrain was removed after this release, on 2026-12-26.)

| Place | Lite, distance 12 | Lite, distance 20 | Vanilla light, distance 12 | Vanilla light, distance 20 |
| --- | --- | --- | --- | --- |
| open | 1.345 / 1.324 = | 1.611 / 1.583 = | 0.946 / 0.934 = | 1.153 / 1.128 = |
| open turning | 1.368 / 1.323 = | 1.711 / 1.603, -6.3 % | 0.988 / 0.944 = | 1.258 / 1.164, -7.4 % |
| forest | 1.344 / 1.340 = | 1.506 / 1.505 = | 0.946 / 0.945 = | 1.104 / 1.097 = |
| forest turning | 1.417 / 1.378 = | 1.599 / 1.550, -3.0 % | 1.048 / 1.000, -4.5 % | 1.219 / 1.156, -5.2 % |
| village | 1.416 / 1.404 = | 1.591 / 1.578 = | 1.087 / 1.064 = | 1.237 / 1.219 = |
| street | 1.480 / 1.451 = | 1.631 / 1.597 = | 1.389 / 1.370 = | 1.536 / 1.510 = |
| cave | 1.207 / 1.205 = | 1.214 / 1.211 = | 1.157 / 1.156 = | 1.158 / 1.154 = |

Measured in Lite for the first time. Level with Sodium standing still, and 3 to 7 % shorter frames while turning at render distance 20. It was never slower.

### Far terrain

With land from the seed out to 32,000 blocks, once all of it was there.

| Measurement | | |
| --- | --- | --- |
| Far terrain on / off, open | 2.130 / 1.341 | off is 37.1 % shorter |
| Far terrain on / off, lake | 1.693 / 1.341 | off is 20.8 % shorter |
| Distance 4 km / 1 / 8 / 16 km | 2.112 / 1.995 / 2.167 / 2.209 | -5.6 %, =, +4.6 % |
| Detail Medium / Low / High / Ultra | 2.104 / 1.692 / 2.701 / 3.375 | -19.6 %, +28.4 %, +60.4 % |
| Water Full / Plain, open and lake | 2.100 / 2.092, 1.694 / 1.698 | = |
| Ambient occlusion on / off, open and lake | 2.107 / 2.094, 1.695 / 1.692 | = |

High and Ultra detail cost twice and four times what the first alpha's table shows (+14 % and +16 % then). Why was not looked into.

**While it refines** (land from the seed made finer in the background; one game, 20 seconds each): 2.127 with everything there, 2.530 at the impact Low, 2.610 at Medium and 2.637 at High. The longest frame was 14, 10 and 22 ms.

### Server

A dedicated server, milliseconds a tick, the row on against off.

| Scene and row | on | off | |
| --- | --- | --- | --- |
| 3,000 items at rest: `server.resting_items` | 2.213 | 9.233 | on is 76 % shorter |
| 3,000 half stacks that get older: `server.resting_items` | 2.294 | 9.428 | on is 76 % shorter |
| 1,500 lit TNT at rest: `world.resting_tnt` | 1.296 | 6.276 | on is 79 % shorter |
| 25 TNT that go off every second: `world.blast_blocks` | 0.764 | 1.124 | on is 32 % shorter |
| 25 TNT that go off every second: `world.resting_tnt` | 0.633 | 0.802 | on is 21 % shorter |
| 25 TNT that go off every second: all rows | 0.612 | 1.166 | on is 48 % shorter |
| 300 villagers: `world.nearest_sort`, `world.quiet_tickets`, all rows | 6.751, 6.605, 6.394 | 6.804, 6.542, 6.381 | = |
| 40 players and 400 mobs: `server.locator_bar` | 9.094 | 10.625 | on is 14 % shorter |
| 40 players and 400 mobs: `world.fast_tracking` | 9.007 | 9.882 | on is 9 % shorter |
| 40 players and 400 mobs: `network.shared_entity_packets`, `network.still_positions`, `network.compression` | 8.658, 9.555, 8.536 | 8.817, 8.745, 8.491 | = |
| 40 players and 400 mobs: all rows | 8.459 | 11.217 | on is 25 % shorter |

- **Dropped items at rest** were 6.9 against 10.2 ms in the first alpha, before the row stopped looking at every item the game's way as well. Now 2.2 against 9.2. Half stacks that age and merge, which had not been run, give the same.
- **TNT that really goes off** had not been run either: the rows together halve the tick.
- The villager rows and the three network rows still show nothing by the tick.

### Not timed in this round

Rain and snow, a held light, the sway of plants, relief and bounced light, HDR, the upscalers, start-up, memory beyond the two readings above, anything beside Lithium, and Lightwork against other mods. One planned run, a comparison of two ways for sunbeams to land, needs a trial build that no longer exists and was left out.
