// Lights that move and that are drawn as lamps. The game's own light, which has everything a lamp in the world shines on, has
// nothing of them, so they bring their part of it along. See OwnLights.
layout(std140) uniform u_HeldLights {
    int u_HeldLightCount;
    vec4 u_HeldLight[16]; // relative to the camera, w: level of light there
};

uniform sampler2D u_LightTex;

const float FALLOFF = 15.0 / 7.75; // same as in Glow

vec3 heldLightmap(float level, float skyLevel) {
    return textureLod(u_LightTex, (vec2(level * 16.0, skyLevel) + 8.0) / 256.0, 0.0).rgb;
}

// What one of them adds to the light of a surface. As in the game only the brightest light counts, from where there is one
// already, but all that shine there have a share in it. So two torches are as bright as one, and where one of them is in the
// way of something the other is still there. lightCoord is the game's light, 16 a level.
vec3 heldLight(int index, vec3 position, vec2 lightCoord) {
    float brightest = 0.0;
    float total = 0.0;
    float own = 0.0;

    for (int i = 0; i < u_HeldLightCount; i++) {
        float level = max(u_HeldLight[i].w - distance(position, u_HeldLight[i].xyz) * FALLOFF, 0.0);
        brightest = max(brightest, level);
        total += level * level;
        own = i == index ? level * level : own;
    }

    float known = lightCoord.x / 16.0;

    if (own <= 0.0 || brightest <= known) {
        return vec3(0.0);
    }

    return max(heldLightmap(brightest, lightCoord.y) - heldLightmap(known, lightCoord.y), 0.0) * own / total;
}
