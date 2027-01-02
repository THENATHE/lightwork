#ifndef LIGHTWORK_LIGHT_POST_REFLECTIONS_GLSL
#define LIGHTWORK_LIGHT_POST_REFLECTIONS_GLSL

// What a surface reflects of a light and of the sky, by how rough it is and how shallow it is seen
// (Shiny surfaces: Full). From Vibrancy: Vulkanized's faux PBR. Here because near terrain has it in
// The lighting module's light passes and far water in far terrain's own shader. No uniforms: the colours of the
// sky and the strength are the caller's.

const float LIGHTWORK_SHINE_RAYLEIGH = 5.0;
const float LIGHTWORK_SHINE_TILT = 0.2;
const float LIGHTWORK_SHINE_LIGHT_SIZE = 0.2; // lights aren't points, their reflection can't be smaller than this roughness makes it
const float LIGHTWORK_SHINE_BRIGHTNESS = 2.0;
const float LIGHTWORK_SHINE_LIMIT = 1.2;
const float LIGHTWORK_SHINE_WATER = 0.05; // roughness of water, as in rtx/surface/water.json
const float LIGHTWORK_SHINE_ICE = 0.12;   // and of ice

struct LightworkSky {
    vec3 above;
    vec3 horizon;
    vec4 glow; // sunrise and sunset, w: how much of it there is
    vec3 glowDirection;
};

vec3 lightwork_shine_direction(vec3 v) {
    float size = length(v);
    return size > 1e-12 ? v / size : vec3(0.0);
}

// Rayleigh's criterion: whether a surface is rough depends on how far apart light from the top and the bottom of its bumps
// arrives, and that shrinks with the cosine of the angle. Seen shallow enough, everything is smooth. Returns how much so.
float lightwork_shine_smoothness(float roughness, float cosine) {
    float phase = LIGHTWORK_SHINE_RAYLEIGH * roughness * cosine;
    return exp(-phase * phase);
}

float lightwork_shine_fresnel(float cosine) {
    float grazing = 1.0 - clamp(cosine, 0.0, 1.0);
    float squared = grazing * grazing;
    return 0.04 + 0.96 * squared * squared * grazing;
}

// Bumps matter less where the surface counts as smooth. tilt is which way the texel leans.
vec3 lightwork_shine_normal(vec3 normal, vec3 tilt, float roughness, float cosine) {
    return normalize(normal + tilt * LIGHTWORK_SHINE_TILT * (1.0 - lightwork_shine_smoothness(roughness, cosine)));
}

// The reflection of a light as a GGX highlight. To be multiplied by the light's colour.
vec3 lightwork_shine_highlight(vec3 normal, vec3 tilt, float roughness, vec3 toCamera, vec3 toLight, vec3 blockColor) {
    vec3 halfway = normalize(toCamera + toLight);
    float cosine = max(dot(toCamera, halfway), 0.0);
    vec3 bumpyNormal = lightwork_shine_normal(normal, tilt, roughness, cosine);
    float lightCosine = max(dot(bumpyNormal, toLight), 0.0);
    float viewCosine = max(dot(bumpyNormal, toCamera), 0.0);
    float halfCosine = max(dot(bumpyNormal, halfway), 0.0);

    float seenRoughness = max(roughness * mix(1.0, 0.35, lightwork_shine_smoothness(roughness, cosine)), LIGHTWORK_SHINE_LIGHT_SIZE);
    float alpha = seenRoughness * seenRoughness;
    float spread = halfCosine * halfCosine * (alpha * alpha - 1.0) + 1.0;
    float distribution = alpha * alpha / (3.14159 * spread * spread);
    float masking = 0.5 / max(mix(2.0 * lightCosine * viewCosine, lightCosine + viewCosine, alpha), 0.05);
    // rough ground swallows most of it at any angle
    float amount = distribution * masking * lightwork_shine_fresnel(cosine) * lightCosine * mix(1.0, 0.1, roughness);

    // metal colours what it reflects, and what isn't metal hardly has a highlight to show it
    float brightest = max(blockColor.r, max(blockColor.g, blockColor.b));
    vec3 tint = brightest > 0.0 ? mix(vec3(1.0), blockColor / brightest, 0.5) : vec3(1.0);
    return tint * min(amount * LIGHTWORK_SHINE_BRIGHTNESS, LIGHTWORK_SHINE_LIMIT);
}

// The colour of the sky that a face reflects when it is seen from a shallow angle
vec3 lightwork_shine_sky(vec3 normal, vec3 tilt, float roughness, vec3 toCamera, LightworkSky sky) {
    float cosine = max(dot(normal, toCamera), 0.0);
    vec3 reflected = reflect(-toCamera, lightwork_shine_normal(normal, tilt, roughness, cosine));
    float up = reflected.y;

    // below the horizon there is ground, which isn't reflected
    float visible = smoothstep(-0.05, 0.15, up);

    if (visible <= 0.0) {
        return vec3(0.0);
    }

    float towardsGlow = max(dot(lightwork_shine_direction(vec3(reflected.x, 0.0, reflected.z)), lightwork_shine_direction(vec3(sky.glowDirection.x, 0.0, sky.glowDirection.z))), 0.0);
    vec3 seen = mix(sky.horizon, sky.above, smoothstep(0.0, 0.6, up));
    seen = mix(seen, sky.glow.rgb, sky.glow.w * towardsGlow * towardsGlow * (1.0 - smoothstep(0.0, 0.5, up)));

    // bumps hide each other at shallow angles, rough ground never becomes a mirror
    float amount = lightwork_shine_fresnel(cosine) * lightwork_shine_smoothness(roughness, cosine) * mix(0.8, 0.06, sqrt(roughness));
    return seen * amount * visible;
}

#endif
