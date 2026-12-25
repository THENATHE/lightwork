// Where rays go that share the size of a light between them.
const float GOLDEN_ANGLE = 2.39996323;
// One step around a spiral, for loops that would ask for the sine and cosine of the next angle otherwise.
const mat2 GOLDEN_TURN = mat2(cos(GOLDEN_ANGLE), sin(GOLDEN_ANGLE), -sin(GOLDEN_ANGLE), cos(GOLDEN_ANGLE));

// The same for all pixels of a texel, and wherever the origin of the structure is, as that moves by whole sections
float rotationOf(vec3 position) {
    uvec3 texel = uvec3(ivec3(floor(position * 16.0)) & 255);
    uint hash = texel.x * 73856093u ^ texel.y * 19349663u ^ texel.z * 83492791u;
    hash = (hash ^ (hash >> 13)) * 1274126177u;
    return float((hash ^ (hash >> 16)) & 0xFFFFu) / 65536.0 * 6.2831853;
}

// Two directions across a way, for going around it in a circle
void acrossOf(vec3 axis, out vec3 tangent, out vec3 bitangent) {
    tangent = normalize(cross(axis, abs(axis.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    bitangent = cross(axis, tangent);
}
