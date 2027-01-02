// Which part of a model is seen where several are in the same place, such as armour and its trim, or a shield and its
// patterns. Light is added to what is on screen, so with every part adding its own it would count several times there. See
// EntityLayers, which draws the parts into these two before any light.
layout(location = 8) flat in int v_Vertex;

uniform sampler2D u_LayerTex; // which vertex the part on top begins its triangle with
uniform sampler2D u_LayerColorTex; // the colour of all parts together

// same as in EntityBatch.Layers
const float LAYERS_STACKED = 1.0; // others can lie on it
const float LAYERS_PAINTED = 2.0; // blended with what is below

// Whether another part hides this one. layers says how it is drawn, 0 if there is only one.
bool isUnderLayer(float layers) {
    if (layers <= 0.0) {
        return false;
    }

    ivec3 bytes = ivec3(texelFetch(u_LayerTex, ivec2(gl_FragCoord.xy), 0).rgb * 255.0 + 0.5);
    int onTop = (bytes.r | bytes.g << 8 | bytes.b << 16) - 1;
    // three bytes are enough for 16 million vertices, more than any frame has
    return onTop >= 0 && onTop != (v_Vertex & 0xFFFFFF);
}

// Paint lets what is below through, so light falls on the colour of both.
vec4 withLayersBelow(vec4 color, float layers) {
    return layers == LAYERS_PAINTED ? vec4(texelFetch(u_LayerColorTex, ivec2(gl_FragCoord.xy), 0).rgb, 1.0) : color;
}
