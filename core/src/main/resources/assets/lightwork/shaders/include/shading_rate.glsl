#ifndef LIGHTWORK_SHADING_RATE_GLSL
#define LIGHTWORK_SHADING_RATE_GLSL

// "Coarser land in the dark" (render.pipeline.LandShading): a face that hardly shows any of its texture, as it is dark there
// or the fog hides it, is worked out once for every two by two pixels. Its outline stays as fine as ever. Only Sodium's solid
// terrain, since the edge of a hole is where the texture says.

// A reload switch (ReloadDefines), left out on graphics cards that can't do it.
#define LIGHTWORK_SHADING_RATE

#if defined(LIGHTWORK_SHADING_RATE) && !defined(ALPHA_CUTOUT)
#define LIGHTWORK_COARSE_FACES
#endif

#endif
