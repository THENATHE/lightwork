// What the rays of the lamps found for the pixels of the screen (lamp_rays/answers.fsh), two words for each pixel.
// Every lamp has a slot in them, which it shares with no lamp whose light gets to any place its own gets to
// (LampSlots). A slot is one bit: whether the lamp is seen from there.

const int LAMP_SLOT_IS_NEW = 256;
// above the slot, its mark and how far the nearest mob is: how much of its shadows the lamp casts, in 255ths
const int LAMP_SHADOWS_SHIFT = 16;
// above that: which group of lamps it is in that share their rays (LampGroups), 0 for a lamp by itself. Those of a group
// follow one another in every list, the one that rays go to first.
const int LAMP_GROUP_SHIFT = 24;

// What the pass has in place of which way a surface faces (lightwork_mask_facing) for a mob or something else that moves. At the
// outline of one the depth doesn't say that well, and a mob has no walls whose shadows could end up on its floor: whatever is as
// far away is the mob, on every side of it, and the pass asks for every lamp there, also those behind the side it sees.
const float LAMP_FACING_OF_MOBS = 5.0 / 8.0;

#ifdef LAMP_TINTS
// Where hardware rays found the answers, stained glass can have coloured some of the light. The colour that all of it together has
// left is in the last word above the facing, nine bits for each part, and none of these is missing where no glass was in the way.
const int LAMP_TINT_SHIFT = 4;
const uint LAMP_NO_TINT = 0x7FFFFFFu;

uint packLampTint(vec3 tint) {
    uvec3 parts = uvec3(clamp(tint, 0.0, 1.0) * 511.0 + 0.5);
    return parts.r | parts.g << 9 | parts.b << 18;
}

vec3 unpackLampTint(uint tint) {
    return vec3(uvec3(tint, tint >> 9, tint >> 18) & 511u) / 511.0;
}

// for what the pass has of a pixel, which may be nothing
uint lampTintOf(uvec4 found) {
    return found.w == 0u ? LAMP_NO_TINT : found.w >> LAMP_TINT_SHIFT;
}

uint lampFacingOf(uvec4 found) {
    return found.w & 15u;
}
#else
uint lampFacingOf(uvec4 found) {
    return found.w;
}
#endif

// How much of the lamp with a slot is seen: 0 or 1.
float readLampAnswer(uvec2 answers, int slot) {
    uint word = slot < 32 ? answers.x : answers.y;
    return float(word >> uint(slot & 31) & 1u);
}

uvec2 writeLampAnswer(uvec2 answers, int slot, float seen) {
    uint bit = 1u << uint(slot & 31);
    uint value = seen > 0.5 ? bit : 0u;
    return slot < 32 ? uvec2(answers.x & ~bit | value, answers.y) : uvec2(answers.x, answers.y & ~bit | value);
}
