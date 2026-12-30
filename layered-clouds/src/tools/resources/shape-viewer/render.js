// Draws the faces as Lightwork does. The clouds' vertex shader is the mod's clouds/layered.vsh with the parts that need a
// world left out (haze, lightning, water, the fade at the end of the reach); the light it is given follows the mod's
// CelestialLight and SkyFogFeature for a time of day.

const OPACITY = [0.88, 0.82, 0.74, 0.62];
const LOOKS = {drawn: 0, heights: 1, silhouette: 2};

const CLOUD_VERTEX = `#version 300 es
precision highp float;
precision highp int;
invariant gl_Position;

layout(location = 0) in ivec2 Face;

uniform mat4 ViewProjection;
uniform vec3 CloudOrigin;
uniform float StepHeight;
uniform float CloudCell;
uniform float CloudOpacity;
uniform vec4 CloudColour;
uniform vec4 LiteSunDirection;
uniform vec4 LiteMoonDirection;
uniform vec4 LiteSunColor;
uniform vec4 LiteAmbientColor;
uniform vec4 LiteHazeColor;
uniform vec4 LiteSunGlow;
uniform int Look;
uniform float LowestStep;

flat out vec4 faceColor;
out vec3 boxPlace;
flat out int faceSide;

const int DOWN = 0;
const int UP = 1;
const int WEST = 4;

const vec3 CORNERS[24] = vec3[](
    vec3(0.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0), vec3(1.0, 0.0, 1.0), vec3(0.0, 0.0, 1.0),
    vec3(0.0, 1.0, 0.0), vec3(0.0, 1.0, 1.0), vec3(1.0, 1.0, 1.0), vec3(1.0, 1.0, 0.0),
    vec3(0.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(1.0, 1.0, 0.0), vec3(1.0, 0.0, 0.0),
    vec3(0.0, 0.0, 1.0), vec3(1.0, 0.0, 1.0), vec3(1.0, 1.0, 1.0), vec3(0.0, 1.0, 1.0),
    vec3(0.0, 0.0, 0.0), vec3(0.0, 0.0, 1.0), vec3(0.0, 1.0, 1.0), vec3(0.0, 1.0, 0.0),
    vec3(1.0, 0.0, 0.0), vec3(1.0, 1.0, 0.0), vec3(1.0, 1.0, 1.0), vec3(1.0, 0.0, 1.0)
);
const int QUAD[6] = int[](0, 1, 2, 0, 2, 3);

const vec3 NORMALS[6] = vec3[](
    vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, -1.0),
    vec3(0.0, 0.0, 1.0), vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0)
);
const float SIDE_SHADE[6] = float[](0.72, 1.0, 0.84, 0.84, 0.92, 0.92);

vec3 faceLight(int side, float stepsOver, float storm) {
    vec3 normal = NORMALS[side];
    float daylight = LiteSunColor.a;
    float sunFacing = max(dot(normal, LiteSunDirection.xyz), 0.0);
    vec3 sunlit = mix(vec3(1.0), LiteSunColor.rgb, 0.55);
    vec3 skyShade = mix(vec3(0.74, 0.78, 0.86), LiteHazeColor.rgb * 1.1, 0.35);
    float lit = side == UP ? 1.0 : (side == DOWN ? 0.3 : 0.72);
    vec3 light = mix(skyShade, sunlit, lit) * SIDE_SHADE[side];
    light *= mix(0.94, 1.06, sunFacing);
    float lowSun = 1.0 - smoothstep(0.05, 0.45, abs(LiteSunDirection.w));
    light += LiteSunGlow.rgb * (0.35 + 0.65 * lowSun) * sunFacing * (1.0 - daylight * 0.55) * 1.8;
    float under = side == UP ? 0.2 : (side == DOWN ? 1.0 : 0.45);
    float mass = smoothstep(0.0, 22.0, stepsOver) * under * 0.36;
    float stormy = storm * (side == UP ? 0.06 : mix(0.18, 0.6, under));
    vec3 stormTint = mix(vec3(1.0), vec3(0.85, 0.89, 0.97), storm);
    return light * stormTint * (1.0 - min(mass + stormy, 0.8));
}

const float DECK_WALL_SHADE = 0.8;
const float DECK_WALL_FULL = 4.0;
const float DECK_WALL_NONE = 10.0;

vec3 deckWallLight(int side, float stepsOver, float storm, float middleStep) {
    vec3 light = faceLight(side, stepsOver, storm);
    if (side <= UP || storm <= 0.0) {
        return light;
    }
    float low = 1.0 - smoothstep(DECK_WALL_FULL, DECK_WALL_NONE, middleStep);
    return mix(light, faceLight(DOWN, stepsOver, storm), DECK_WALL_SHADE * storm * low);
}

// Not the mod's: undersides coloured by how many steps they lie over the cloud's lowest, everything else plain.
vec3 underside(int steps) {
    const vec3 BANDS[8] = vec3[](vec3(0.13, 0.27, 0.62), vec3(0.16, 0.53, 0.80), vec3(0.19, 0.72, 0.68), vec3(0.45, 0.82, 0.42),
        vec3(0.86, 0.86, 0.30), vec3(0.96, 0.67, 0.22), vec3(0.92, 0.42, 0.22), vec3(0.78, 0.20, 0.28));
    return BANDS[clamp(steps, 0, 7)];
}

void main() {
    int look = Face.y;
    int step = look & 127;
    int side = (look >> 7) & 7;
    int run = ((look >> 13) & 31) + 1;
    float stepsOver = float((look >> 22) & 31);
    float storm = float((look >> 27) & 31) / 31.0;
    int cellX = (Face.x << 18) >> 18;
    int cellZ = (Face.x << 4) >> 18;
    float depth = float(((Face.x >> 28) & 15) + 1);

    vec3 size = vec3(CloudCell, StepHeight, CloudCell);
    if (side < WEST) {
        size.x *= float(run);
    } else {
        size.z *= float(run);
    }
    if (side <= UP) {
        size.z *= depth;
    } else {
        size.y *= depth;
    }
    vec3 boxCorner = vec3(float(cellX) * CloudCell, float(step) * StepHeight, float(cellZ) * CloudCell);
    vec3 inCloud = boxCorner + CORNERS[side * 4 + QUAD[gl_VertexID]] * size;
    gl_Position = ViewProjection * vec4(CloudOrigin + inCloud, 1.0);
    boxPlace = inCloud / vec3(CloudCell, StepHeight, CloudCell);
    faceSide = side;

    float middleStep = float(step) + (side <= UP ? 0.0 : depth * 0.5);
    vec3 colour = CloudColour.rgb * deckWallLight(side, stepsOver, storm, middleStep);
    float moonUp = clamp(LiteMoonDirection.w * 4.0, 0.0, 1.0) * LiteAmbientColor.a;
    colour += vec3(0.07, 0.08, 0.11) * CloudColour.a * (0.35 + 0.65 * max(dot(NORMALS[side], LiteMoonDirection.xyz), 0.0)) * moonUp
        * (1.0 - 0.6 * storm);
    faceColor = vec4(colour, mix(CloudOpacity, 0.96, storm));
    if (Look == ${LOOKS.heights}) {
        faceColor = vec4(side == DOWN ? underside(step - int(LowestStep)) : vec3(0.80) * SIDE_SHADE[side], 1.0);
    } else if (Look == ${LOOKS.silhouette}) {
        faceColor = vec4(0.10, 0.12, 0.16, 1.0);
    }
}
`;

const CLOUD_FRAGMENT = `#version 300 es
precision highp float;

flat in vec4 faceColor;
in vec3 boxPlace;
flat in int faceSide;

uniform float Outlines;

out vec4 fragColor;

void main() {
    vec2 place = faceSide <= 1 ? boxPlace.xz : faceSide <= 3 ? boxPlace.xy : boxPlace.zy;
    vec2 perPixel = fwidth(place);
    vec2 toEdge = abs(fract(place - 0.5) - 0.5) / max(perPixel, 1.0e-6);
    float line = 1.0 - clamp(min(toEdge.x, toEdge.y) - 0.35, 0.0, 1.0);
    // Boxes only a few pixels wide would be nothing but lines.
    line *= 1.0 - smoothstep(0.15, 0.4, max(perPixel.x, perPixel.y));
    fragColor = vec4(mix(faceColor.rgb, faceColor.rgb * 0.35, line * Outlines), faceColor.a);
}
`;

const SKY_VERTEX = `#version 300 es
precision highp float;
uniform mat4 InverseViewProjection;
out vec3 direction;
void main() {
    vec2 corner = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
    gl_Position = vec4(corner, 0.0, 1.0);
    vec4 near = InverseViewProjection * vec4(corner, -1.0, 1.0);
    vec4 far = InverseViewProjection * vec4(corner, 1.0, 1.0);
    direction = far.xyz / far.w - near.xyz / near.w;
}
`;

const SKY_FRAGMENT = `#version 300 es
precision highp float;
in vec3 direction;
uniform vec3 Zenith;
uniform vec3 Horizon;
uniform vec3 Glow;
uniform vec3 SunDirection;
uniform float SunShows;
out vec4 fragColor;
void main() {
    vec3 view = normalize(direction);
    float up = pow(clamp(view.y, 0.0, 1.0), 0.55);
    vec3 colour = mix(Horizon, Zenith, up);
    float toSun = max(dot(view, SunDirection), 0.0);
    colour += Glow * pow(toSun, 6.0) * 0.45;
    colour = mix(colour, vec3(1.0, 0.97, 0.86), smoothstep(0.9990, 0.9994, toSun) * SunShows);
    fragColor = vec4(colour, 1.0);
}
`;

const PLAIN_VERTEX = `#version 300 es
precision highp float;
layout(location = 0) in vec3 Position;
layout(location = 1) in vec3 Color;
uniform mat4 ViewProjection;
uniform vec3 Offset;
out vec3 place;
out vec3 color;
void main() {
    place = Position + Offset;
    color = Color;
    gl_Position = ViewProjection * vec4(place, 1.0);
}
`;

const PLAIN_FRAGMENT = `#version 300 es
precision highp float;
in vec3 place;
in vec3 color;
uniform vec3 Camera;
uniform vec3 Horizon;
uniform float Light;
uniform float IsGround;
out vec4 fragColor;
void main() {
    vec3 seen = color * Light;
    if (IsGround > 0.5) {
        // A line every chunk of 16 blocks, fading before it turns to noise.
        vec2 chunk = place.xz / 16.0;
        vec2 perPixel = fwidth(chunk);
        vec2 toLine = abs(fract(chunk - 0.5) - 0.5) / max(perPixel, 1.0e-6);
        float line = (1.0 - clamp(min(toLine.x, toLine.y), 0.0, 1.0)) * (1.0 - smoothstep(0.05, 0.35, max(perPixel.x, perPixel.y)));
        seen *= 1.0 - 0.22 * line;
        float far = length(place.xz - Camera.xz);
        seen = mix(seen, Horizon, smoothstep(300.0, 6000.0, far));
    }
    fragColor = vec4(seen, 1.0);
}
`;

const smoothstep = (from, to, value) => {
    const t = Math.min(Math.max((value - from) / (to - from), 0), 1);
    return t * t * (3 - 2 * t);
};
const lerp = (from, to, share) => from + (to - from) * share;

/** The mod's light at a time of day in ticks (0 sunrise, 6000 noon), over temperate land, the moon full, in this much rain. */
function lightAt(dayTime, rain, thunder) {
    const fraction = (dayTime / 24000 - 0.25 + 1) % 1;
    const eased = 0.5 - Math.cos(fraction * Math.PI) / 2;
    const angle = (fraction * 2 + eased) / 3 * Math.PI * 2;
    const sun = [-Math.sin(angle), Math.cos(angle), 0];
    const moon = sun.map(each => -each);
    const height = sun[1];

    const daylight = smoothstep(-0.1, 0.25, height);
    const nightTone = 1 - smoothstep(-0.12, 0.02, height);
    const low = 1 - smoothstep(0, 0.45, height);
    const sunColour = height < 0 && moon[1] > 0 ? [0.86, 0.92, 1.08] : [1.06 + 0.06 * low, 1.02 - 0.16 * low, 0.96 - 0.36 * low];

    const day = smoothstep(-0.18, 0.22, height);
    const twilight = Math.exp(-((height / 0.16) ** 2)) * smoothstep(-0.25, -0.05, height);
    const sunGone = 1 - smoothstep(-0.08, 0.03, height);
    const afterglow = twilight * sunGone;
    const moonlight = smoothstep(-0.05, 0.3, moon[1]);
    const sunGlow = 1 - 0.85 * rain;

    const sunUp = twilight * sunGlow * (1 - sunGone);
    const dim = 1 - smoothstep(0.12, 0.45, day);
    const blueHour = afterglow * sunGlow;
    let haze = [
        lerp(0.040 + 0.030 * moonlight, 0xBC / 255, day) * (1 + 0.36 * sunUp) * (1 - 0.22 * blueHour),
        lerp(0.050 + 0.036 * moonlight, 0xD2 / 255, day) * (1 - lerp(0.05, 0.12, dim) * sunUp) * (1 - 0.10 * blueHour),
        lerp(0.085 + 0.050 * moonlight, 0xEE / 255, day) * (1 - lerp(0.30, 0, dim) * sunUp) * (1 + 0.45 * blueHour),
    ];
    const grey = 0.2126 * haze[0] + 0.7152 * haze[1] + 0.0722 * haze[2];
    const darken = (1 - 0.30 * rain) * (1 - 0.25 * thunder);
    haze = haze.map((each, index) => lerp(each, index === 2 ? grey * 1.04 : grey, 0.6 * rain) * darken);

    const strength = Math.max(day, 0.5 * afterglow) * (0.10 + 1.05 * twilight) * (1 - 0.85 * rain) * sunGlow * (1 + 0.15 * twilight);
    const glow = [strength, strength * lerp(lerp(0.90, 0.42, twilight), 0.20, afterglow), strength * lerp(lerp(0.72, 0.12, twilight), 0.32, afterglow)];

    const lit = smoothstep(0, 1, daylight);
    const cloud = [lerp(0.12, 1, lit), lerp(0.135, 1, lit), lerp(0.19, 1, lit), 1];
    // The sky behind is the viewer's own simple one.
    const zenith = [lerp(0.012, 0.30, day), lerp(0.018, 0.52, day), lerp(0.05, 0.90, day)].map(each => lerp(each, grey * 0.75, 0.85 * rain) * darken);
    return {sun, moon, daylight, nightTone, sunColour, haze, glow, cloud, zenith, ground: lerp(0.10, 1, day) * darken, sunShows: height > -0.05 ? 1 - rain : 0};
}

/** Column-major 4 by 4 matrices, as WebGL takes them. */
function multiply(a, b) {
    const product = new Float32Array(16);
    for (let column = 0; column < 4; column++) {
        for (let row = 0; row < 4; row++) {
            for (let each = 0; each < 4; each++) {
                product[column * 4 + row] += a[each * 4 + row] * b[column * 4 + each];
            }
        }
    }
    return product;
}

function perspective(fieldOfView, aspect, near, far) {
    const scale = 1 / Math.tan(fieldOfView / 2);
    return new Float32Array([scale / aspect, 0, 0, 0, 0, scale, 0, 0, 0, 0, (far + near) / (near - far), -1, 0, 0, 2 * far * near / (near - far), 0]);
}

/** The view from a place, turned by yaw (0 looks along -z) and pitch (up is positive). */
function viewFrom([x, y, z], yaw, pitch) {
    const [sinYaw, cosYaw, sinPitch, cosPitch] = [Math.sin(yaw), Math.cos(yaw), Math.sin(pitch), Math.cos(pitch)];
    const right = [cosYaw, 0, sinYaw];
    const up = [-sinYaw * sinPitch, cosPitch, cosYaw * sinPitch];
    const back = [-sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch];
    const along = axis => -(axis[0] * x + axis[1] * y + axis[2] * z);
    return new Float32Array([right[0], up[0], back[0], 0, right[1], up[1], back[1], 0, right[2], up[2], back[2], 0, along(right), along(up), along(back), 1]);
}

/** The inverse of a projection times a view, taken apart rather than worked out in general. */
function inverseOf(projection, view) {
    const inverseProjection = new Float32Array(16);
    inverseProjection[0] = 1 / projection[0];
    inverseProjection[5] = 1 / projection[5];
    inverseProjection[11] = 1 / projection[14];
    inverseProjection[14] = -1;
    inverseProjection[15] = projection[10] / projection[14];
    // The sky only needs directions, so the view's turn is enough: its transpose.
    const turn = new Float32Array([view[0], view[4], view[8], 0, view[1], view[5], view[9], 0, view[2], view[6], view[10], 0, 0, 0, 0, 1]);
    return multiply(turn, inverseProjection);
}

/** Boxes of one colour each as triangles: {from, to, color}. */
function plainBoxes(boxes) {
    const corners = [[0, 0, 0], [1, 0, 0], [1, 1, 0], [0, 1, 0], [0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]];
    const sides = [[[0, 1, 5, 4], 0.6], [[3, 7, 6, 2], 1.0], [[0, 3, 2, 1], 0.8], [[4, 5, 6, 7], 0.8], [[0, 4, 7, 3], 0.9], [[1, 2, 6, 5], 0.9]];
    const data = [];
    for (const {from, to, color} of boxes) {
        for (const [quad, shade] of sides) {
            for (const corner of [0, 1, 2, 0, 2, 3]) {
                const place = corners[quad[corner]].map((share, axis) => lerp(from[axis], to[axis], share));
                data.push(...place, ...color.map(each => each * shade));
            }
        }
    }
    return new Float32Array(data);
}

/** A player 2 blocks tall, standing at 0, 0, 0. */
const PLAYER = [
    {from: [-0.25, 0, -0.125], to: [0.25, 0.75, 0.125], color: [0.22, 0.24, 0.62]},
    {from: [-0.25, 0.75, -0.125], to: [0.25, 1.5, 0.125], color: [0.05, 0.62, 0.62]},
    {from: [-0.5, 0.75, -0.125], to: [-0.25, 1.5, 0.125], color: [0.72, 0.52, 0.40]},
    {from: [0.25, 0.75, -0.125], to: [0.5, 1.5, 0.125], color: [0.72, 0.52, 0.40]},
    {from: [-0.25, 1.5, -0.25], to: [0.25, 2, 0.25], color: [0.80, 0.60, 0.47]},
];
/** The stone it stands on where it is set beside a cloud in the air. */
const PAD = {from: [-1.5, -0.5, -1.5], to: [1.5, 0, 1.5], color: [0.42, 0.42, 0.44]};
const GROUND_HALF = 12000;

class Renderer {
    constructor(canvas) {
        const gl = canvas.getContext('webgl2', {antialias: true, alpha: false, preserveDrawingBuffer: true});
        if (!gl) {
            throw new Error('This browser has no WebGL 2, which the viewer draws with.');
        }
        this.gl = gl;
        this.canvas = canvas;
        this.clouds = this.program(CLOUD_VERTEX, CLOUD_FRAGMENT);
        this.sky = this.program(SKY_VERTEX, SKY_FRAGMENT);
        this.plain = this.program(PLAIN_VERTEX, PLAIN_FRAGMENT);
        this.empty = gl.createVertexArray();
        this.player = this.plainMesh(plainBoxes([...PLAYER, PAD]));
        const [near, far, green] = [-GROUND_HALF, GROUND_HALF, [0.36, 0.47, 0.28]];
        this.ground = this.plainMesh(new Float32Array([[near, near], [near, far], [far, far], [near, near], [far, far], [far, near]]
            .flatMap(([x, z]) => [x, 0, z, ...green])));
    }

    program(vertex, fragment) {
        const {gl} = this;
        const program = gl.createProgram();
        for (const [type, source] of [[gl.VERTEX_SHADER, vertex], [gl.FRAGMENT_SHADER, fragment]]) {
            const shader = gl.createShader(type);
            gl.shaderSource(shader, source);
            gl.compileShader(shader);
            if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
                throw new Error(gl.getShaderInfoLog(shader));
            }
            gl.attachShader(program, shader);
        }
        gl.linkProgram(program);
        if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
            throw new Error(gl.getProgramInfoLog(program));
        }
        const places = {};
        for (let index = 0; index < gl.getProgramParameter(program, gl.ACTIVE_UNIFORMS); index++) {
            const {name} = gl.getActiveUniform(program, index);
            places[name] = gl.getUniformLocation(program, name);
        }
        return {program, places};
    }

    plainMesh(data) {
        const {gl} = this;
        const vertices = gl.createVertexArray();
        gl.bindVertexArray(vertices);
        gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
        gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
        for (let attribute = 0; attribute < 2; attribute++) {
            gl.enableVertexAttribArray(attribute);
            gl.vertexAttribPointer(attribute, 3, gl.FLOAT, false, 24, attribute * 12);
        }
        return {vertices, count: data.length / 6};
    }

    /** Puts a cloud's faces on the graphics card, two words a face as the mod does. */
    upload(mesh) {
        const {gl} = this;
        const vertices = gl.createVertexArray();
        const buffer = gl.createBuffer();
        gl.bindVertexArray(vertices);
        gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
        gl.bufferData(gl.ARRAY_BUFFER, mesh.words, gl.STATIC_DRAW);
        gl.enableVertexAttribArray(0);
        gl.vertexAttribIPointer(0, 2, gl.INT, 8, 0);
        gl.vertexAttribDivisor(0, 1);
        return {vertices, buffer, count: mesh.count};
    }

    free(uploaded) {
        this.gl.deleteBuffer(uploaded.buffer);
        this.gl.deleteVertexArray(uploaded.vertices);
    }

    /**
     * Draws one pane.
     *
     * @param pane   its rectangle in the canvas's pixels from the bottom left
     * @param camera {place, yaw, pitch, fieldOfView}
     * @param scene  {parts: [{faces, origin, cell, opacity, lowest}], players: [place], groundY, look, outlines, light}
     * @returns the view and projection, to place labels with
     */
    draw(pane, camera, scene) {
        const {gl} = this;
        const {light} = scene;
        gl.viewport(pane.x, pane.y, pane.width, pane.height);
        gl.scissor(pane.x, pane.y, pane.width, pane.height);
        gl.enable(gl.SCISSOR_TEST);
        gl.depthMask(true);
        gl.colorMask(true, true, true, true);
        gl.disable(gl.BLEND);
        gl.clear(gl.DEPTH_BUFFER_BIT);
        const projection = perspective(camera.fieldOfView, pane.width / pane.height, 0.5, 20000);
        const view = viewFrom(camera.place, camera.yaw, camera.pitch);
        const viewProjection = multiply(projection, view);

        gl.disable(gl.DEPTH_TEST);
        gl.useProgram(this.sky.program);
        gl.bindVertexArray(this.empty);
        gl.uniformMatrix4fv(this.sky.places.InverseViewProjection, false, inverseOf(projection, view));
        gl.uniform3fv(this.sky.places.Zenith, light.zenith);
        gl.uniform3fv(this.sky.places.Horizon, light.haze);
        gl.uniform3fv(this.sky.places.Glow, light.glow);
        gl.uniform3fv(this.sky.places.SunDirection, light.sun);
        gl.uniform1f(this.sky.places.SunShows, light.sunShows);
        gl.drawArrays(gl.TRIANGLES, 0, 3);

        gl.enable(gl.DEPTH_TEST);
        gl.depthFunc(gl.LESS);
        gl.useProgram(this.plain.program);
        gl.uniformMatrix4fv(this.plain.places.ViewProjection, false, viewProjection);
        gl.uniform3fv(this.plain.places.Camera, camera.place);
        gl.uniform3fv(this.plain.places.Horizon, light.haze);
        gl.uniform1f(this.plain.places.Light, light.ground);
        // From under the ground there is none, so a cloud can be looked at from straight below.
        if (camera.place[1] > scene.groundY) {
            gl.uniform1f(this.plain.places.IsGround, 1);
            this.drawPlain(this.ground, [0, scene.groundY, 0]);
        }
        gl.uniform1f(this.plain.places.IsGround, 0);
        scene.players.forEach(place => this.drawPlain(this.player, place));

        this.drawClouds(viewProjection, scene);
        return viewProjection;
    }

    drawPlain(mesh, offset) {
        const {gl} = this;
        gl.uniform3fv(this.plain.places.Offset, offset);
        gl.bindVertexArray(mesh.vertices);
        gl.drawArrays(gl.TRIANGLES, 0, mesh.count);
    }

    /** Twice over the same faces, as the mod draws them: the depth, then the colour of the nearest face over the picture. */
    drawClouds(viewProjection, {parts, look, outlines, light}) {
        const {gl} = this;
        const {program, places} = this.clouds;
        gl.useProgram(program);
        gl.uniformMatrix4fv(places.ViewProjection, false, viewProjection);
        gl.uniform1f(places.StepHeight, manifest.step);
        gl.uniform4fv(places.CloudColour, light.cloud);
        gl.uniform4f(places.LiteSunDirection, ...light.sun, light.sun[1]);
        gl.uniform4f(places.LiteMoonDirection, ...light.moon, light.moon[1]);
        gl.uniform4f(places.LiteSunColor, ...light.sunColour, light.daylight);
        gl.uniform4f(places.LiteAmbientColor, 1, 1, 1, light.nightTone);
        gl.uniform4f(places.LiteHazeColor, ...light.haze, 0);
        gl.uniform4f(places.LiteSunGlow, ...light.glow, 0);
        gl.uniform1i(places.Look, LOOKS[look]);
        gl.uniform1f(places.Outlines, outlines ? 1 : 0);
        for (const depthPass of [true, false]) {
            gl.colorMask(!depthPass, !depthPass, !depthPass, !depthPass);
            gl.depthMask(depthPass);
            gl.depthFunc(depthPass ? gl.LESS : gl.LEQUAL);
            if (!depthPass) {
                gl.enable(gl.BLEND);
                gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
            }
            for (const part of parts) {
                gl.uniform3fv(places.CloudOrigin, part.origin);
                gl.uniform1f(places.CloudCell, part.cell);
                gl.uniform1f(places.CloudOpacity, part.opacity);
                gl.uniform1f(places.LowestStep, part.lowest);
                gl.bindVertexArray(part.faces.vertices);
                gl.drawArraysInstanced(gl.TRIANGLES, 0, 6, part.faces.count);
            }
        }
        gl.depthMask(true);
    }
}
