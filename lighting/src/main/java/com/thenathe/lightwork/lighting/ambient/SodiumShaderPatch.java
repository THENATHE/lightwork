package com.thenathe.lightwork.lighting.ambient;

/** Adds the lines that read {@link AmbientLight} and give textures depth to Sodium's terrain shaders. Returns null if their place can't be found. */
final class SodiumShaderPatch {
    private SodiumShaderPatch() {
    }

    static String vertex(String source) {
        String patched = insertAfter(source, "#include <sodium:chunk_vertex.glsl>", "\n#include <lightwork:ambient_vertex.glsl>");
        patched = replaceOnce(patched, "texture(u_LightTex, _vert_tex_light_coord)", "takeLight(texture(u_LightTex, _vert_tex_light_coord))");
        return replaceOnce(patched, "gl_Position =", "passAmbientLight(position, u_RegionOffset);\n    gl_Position =");
    }

    static String fragment(String source) {
        String patched = insertAfter(source, "#include <sodium:chunk_material.glsl>", "\n#include <lightwork:ambient_light.glsl>");
        return insertAfter(patched, "color *= v_Color;", """

                #ifndef OIT_ALPHA_ONLY
                #ifdef SURFACE_DEPTH
                    showDepth(color, u_BlockTex, v_TexCoord, v_Color);
                #endif
                    color.rgb *= ambientLight();
                #endif
                """);
    }

    /** Lets a shader read memory by its address. Extensions have to come right after the first line. */
    static String withAddresses(String source) {
        return source.replaceFirst("\n", "\n#extension GL_EXT_buffer_reference : require\n#extension GL_EXT_buffer_reference_uvec2 : require\n");
    }

    private static String insertAfter(String source, String anchor, String text) {
        return replaceOnce(source, anchor, anchor + text);
    }

    /** Also returns null if {@code source} is, so that one failed step is enough to fail all of them. */
    private static String replaceOnce(String source, String old, String replacement) {
        if (source == null) {
            return null;
        }

        int index = source.indexOf(old);
        return index >= 0 && index == source.lastIndexOf(old) ? source.replace(old, replacement) : null;
    }
}
