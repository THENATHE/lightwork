# Third-party notices

Lightwork is MIT licensed, see `LICENSE`. This file lists everything in it that others made, or that was made from the work of others, with each licence in full. `CREDITS.md` says more about the people, and also thanks those whose ideas were used without any of their code. Paths starting with `assets/` are paths in the jar.

## Code

### Vibrancy

- **By:** The Typhothanian. Its history also has commits by Starman.
- **From:** https://github.com/TheTypholorian/vibrancy, https://modrinth.com/mod/vibrancy. Version 6 at commit `b71936c5`, and parts of 4.3.8 at `2429b5dc` and `b8ea42a3`.
- **Used:** code, shaders, light data, textures and option texts. The code was Kotlin and is Java now, rewritten from his files. THENATHE's fork Vibrancy: Vulkanized changed and added to it.
- **Where:** the package `com.thenathe.lightwork.lighting`, `assets/lightwork`, `assets/minecraft/rtx`, `assets/create/rtx` and `assets/minecraft/textures/rtx`. His sky light and flicker are also adapted in the fork's own package, `com.thenathe.lightwork.lighting`. In the repository also `lighting/resource_packs` and `lighting/caustics.kts`.
- **Licence:** MIT. His licence file, unchanged, is `licenses/vibrancy-LICENSE.txt`.

```
The MIT License (MIT)

Copyright (c) 2026 The Typhothanian

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

### FidelityFX SDK: FSR 1 and the FSR 3.1 upscaler

- **By:** Advanced Micro Devices, Inc.
- **From:** https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK, version 1.1.4, and one correction of the sharpening pass (RCAS, its limit for dark texels) from version 2.4.0. That version's notice is the same but for its year: "Copyright (C) 2026 Advanced Micro Devices, Inc.".
- **Used:** the EASU and RCAS shaders of FSR 1 and the FSR 3.1 upscaler's (not its frame generation), ported from compute to fragment passes, with the constants and jitter code beside them.
- **Where:** `assets/lightwork/shaders/post/upscale`, `assets/lightwork/shaders/include/upscale` and the package `com.thenathe.lightwork.render.feature.upscale`.
- **Licence:** MIT. Also in the jar as `META-INF/AMD-FidelityFX-LICENSE.txt`.

```
Copyright (C) 2024 Advanced Micro Devices, Inc.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files(the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and /or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions :

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

### Vectors

- **By:** xsoras (Lamapi).
- **From:** https://modrinth.com/mod/vectors, version 1.6.0, retrieved on 2026-12-12.
- **Used:** two small pieces, adapted: the check that skips RGSS texture reads where they change nothing, and the check that skips the sound listener's update while the camera stands still.
- **Where:** `assets/lightwork/shaders/core/terrain.fsh`, `assets/lightwork/shaders/sodium/block_layer_opaque.fsh`, far terrain's `far_land.fsh`, and `com.thenathe.lightwork.speedups.StillSoundListener`.
- **Licence:** MIT. Vectors ships no licence file and no copyright line, so the notice below is the MIT licence's form with the author's name and the year. The wording is ours.

```
Copyright (c) 2026 xsoras (Lamapi)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Hash without Sine

- **By:** Dave Hoskins.
- **From:** https://www.shadertoy.com/view/4djSRW.
- **Used:** three hash functions, renamed.
- **Where:** `assets/lightwork/shaders/include/noise.glsl` and `assets/lightwork/shaders/include/particle/haze.glsl`.
- **Licence:** MIT.

```
Copyright (c)2014 David Hoskins.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Minimal AgX Implementation

- **By:** Benjamin Wrensch (Missing Deadlines), after AgX by Troy Sobotka, https://github.com/sobotka/AgX.
- **From:** https://iolite-engine.com/blog_posts/minimal_agx_implementation. The site didn't answer when this was written; the Internet Archive has the page.
- **Used:** the two matrices, the range and the polynomial of the AgX tone curve, in a shader and once more in Java, where its scale is worked out.
- **Where:** `assets/lightwork/shaders/post/tonemap.fsh` and `com.thenathe.lightwork.render.feature.lightpost.ColourGradeMath`.
- **Licence:** MIT.

```
Copyright (c) 2024 Missing Deadlines (Benjamin Wrensch)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Catmull-Rom texture filter

- **By:** MJP.
- **From:** https://gist.github.com/TheRealMJP/c83b8c0f46b63f3a88a5986f4fa982b1. Its licence is https://gist.github.com/TheRealMJP/bc503b0b87b643d3505d41eab8b332ae.
- **Used:** the filter that anti-aliasing reads its earlier frames with, ported to GLSL, with five reads instead of nine.
- **Where:** `assets/lightwork/shaders/post/taa.fsh`.
- **Licence:** MIT.

```
Copyright (c) 2019 MJP

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Sodium Density Culling

- **By:** ol1v3.
- **From:** https://github.com/txnimc/SodiumDensityCulling, version 1.0.1 at commit `66fd0456`, https://modrinth.com/mod/sodium-density-culling.
- **Used:** how density culling picks who is left out of a crowd, and how its distances and counts are read. The lines are written anew, but follow his step by step.
- **Where:** `com.thenathe.lightwork.engine.culling.DensityPlan` and `DensityTiers`.
- **Licence:** MIT.

```
Copyright (c) 2026 ol1v3

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Textures and other material

### Big Water's water and lava textures

- **By:** Tec.
- **From:** https://github.com/Tectato/BigWater, its vanilla-style textures. The commit they were taken from wasn't written down.
- **Used:** four textures and their animation files. They were recompressed without loss, and one was cropped to the frames that are shown; `assets/lightwork/textures/fluid/license-bigwater-textures.txt` has the details.
- **Licence:** CC0 1.0 Universal in the repository they came from, https://creativecommons.org/publicdomain/zero/1.0/. Big Water's Modrinth page says CC BY 4.0, https://creativecommons.org/licenses/by/4.0/. The author, the source and the changes are named here, as that licence asks.

### Minecraft's core shaders

The files in `assets/lightwork/shaders/core` are modified copies of Mojang's vanilla shaders, loaded in place of Minecraft's own. `soft.vsh`, `soft.fsh` and `ember_vein.vsh` in `assets/lightwork/shaders/particle` began as Minecraft's particle shader, whose inputs they have to share. These have a part of one of Minecraft's shaders in them, and the rest is new:

- `assets/lightwork/shaders/farterrain/far_land.fsh`: how textures are read with RGSS filtering, from `texture_sampling.glsl`.
- `assets/lightwork/shaders/include/lightmap.glsl`: how the lightmap is read.
- `assets/lightwork/shaders/include/skyfog/atmosphere.glsl`: the amount of the game's own fog, from `fog.glsl`.
- `assets/lightwork/shaders/include/hooks/sky_fog.glsl`: how the game's own fog covers terrain.
- `assets/lightwork/shaders/particle/ember_vein.fsh`: the inputs of the particle shader.

What comes from Minecraft is Mojang's and is not covered by the MIT licence; only the changes are.

### Vibrancy's material textures

How shiny a block is and what light becomes when it passes through one is described by the rules in `assets/minecraft/rtx/material` and `assets/minecraft/rtx/transmission`: ranges, values and hand-drawn masks that follow The Typhothanian's textures. The mod makes the textures from them when it loads, from the block textures in the player's own game and resource packs. Neither those nor anything else made from Minecraft's textures is in the jar. The few textures in `assets/minecraft/textures/rtx/transmission` have nothing from the game in them: those for fire are blank, and those for water are patterns drawn by The Typhothanian's `caustics.kts`. All of this is under Vibrancy's MIT licence, above.

### Soft rain splash sprites

`assets/lightwork/textures/particle/rain_splash_soft_0.png` to `_3.png` have the same shapes as vanilla Minecraft's rain splash sprites, recoloured white. They are a few pixels each, and we treat them as free use.

### Mod icon

`assets/lightwork/icon.png` and `icon-128.png` are a picture of an oak tree made from vanilla Minecraft's oak log and leaf textures by `tools/render_icon.py`. Our position is that it's a transparent, actively artistic free use of those textures.

## Only in the repository, not in the jar

`gradlew` and `gradle/wrapper/gradle-wrapper.jar` are the wrapper of Gradle, Copyright the original authors, under the Apache License 2.0, https://www.apache.org/licenses/LICENSE-2.0. The wrapper's jar carries the licence in its `META-INF`.

## THENATHE's own work from other repositories

**Layered Clouds**, nested in the jar as `META-INF/jars/layered-clouds-<version>.jar` and also used by other mods of THENATHE's, and the overlays module, which began as the mod **Dynamic Overlays**, are Copyright (c) 2026 THENATHE and under the same MIT licence as Lightwork (`LICENSE`). Layered Clouds took the ideas for storm maturity, horizon thinning and the height wave from Dynamic Clouds by Möbius, without any of its code.
