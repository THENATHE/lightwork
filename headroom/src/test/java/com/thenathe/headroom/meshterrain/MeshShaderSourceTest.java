package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.thenathe.headroom.vulkan.ShaderCompiler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.util.shaderc.Shaderc;

/** With the vertex shaders that draw terrain in this mod and in Sodium, and the compiler that comes with the game. */
class MeshShaderSourceTest {
    private static final List<CreateInfo.AttribBinding> SODIUMS_VERTEX = List.of(
            new CreateInfo.AttribBinding(0, 0, 0, GpuFormat.RG32_UINT),
            new CreateInfo.AttribBinding(0, 1, 8, GpuFormat.RGBA8_UNORM),
            new CreateInfo.AttribBinding(0, 2, 12, GpuFormat.RG16_UINT),
            new CreateInfo.AttribBinding(0, 3, 16, GpuFormat.RGBA8_UINT));
    private static final List<String> MODULES = List.of("../core", "../vibrancy", "../api", ".");
    private static final Pattern INCLUDE = Pattern.compile("(?m)^\\s*#include\\s*<(\\w+):([^>]+)>.*$");
    private static final Pattern UNIFORM = Pattern.compile("\\buniform\\s+(?:\\w+\\s+(\\w+)\\s*;|(\\w+)\\s*\\{)");

    private static String readAsset(String namespace, String path) {
        String asset = "assets/" + namespace + "/shaders/" + path;
        try {
            for (String module : MODULES) {
                Path file = Path.of(module, "src/main/resources", asset);
                if (Files.exists(file)) {
                    return Files.readString(file);
                }
            }
            try (var stream = MeshShaderSourceTest.class.getResourceAsStream("/" + asset)) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException | NullPointerException problem) {
            throw new IllegalStateException("no " + asset, problem);
        }
    }

    private static String withIncludes(String source) {
        return INCLUDE.matcher(source).replaceAll(include -> Matcher.quoteReplacement(withIncludes(readAsset(include.group(1), "include/" + include.group(2)))));
    }

    private static String preprocess(String shader, String... defines) {
        String[] name = shader.split(":");
        long options = Shaderc.shaderc_compile_options_initialize();
        try {
            Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2);
            for (String define : defines) {
                Shaderc.shaderc_compile_options_add_macro_definition(options, define, "");
            }
            return ShaderCompiler.preprocess(shader, Shaderc.shaderc_vertex_shader, withIncludes(readAsset(name[0], name[1])), options);
        } finally {
            Shaderc.shaderc_compile_options_release(options);
        }
    }

    /** Any numbers do, as the game counts them itself. */
    private static List<CreateInfo.Uniform> uniformsOf(String source) {
        List<CreateInfo.Uniform> uniforms = new ArrayList<>();
        Set<String> known = new HashSet<>();
        Matcher uniform = UNIFORM.matcher(source);
        while (uniform.find()) {
            String name = uniform.group(1) != null ? uniform.group(1) : uniform.group(2);
            if (known.add(name)) {
                uniforms.add(new CreateInfo.Uniform(name, 0, uniforms.size(), UniformType.UNIFORM_BUFFER, null));
            }
        }
        return uniforms;
    }

    private static String generate(String vertexShader) throws MeshShaderSource.Unsupported {
        return MeshShaderSource.generate(vertexShader, SODIUMS_VERTEX, uniformsOf(vertexShader),
                ShaderCompiler.read("meshterrain/buffers.glsl"), ShaderCompiler.read("meshterrain/terrain.mesh"));
    }

    private static void compile(String name, String mesh) {
        Shaderc.shaderc_result_release(ShaderCompiler.compile(name, Shaderc.shaderc_mesh_shader, mesh, false));
    }

    @ParameterizedTest
    @DisplayName("every shader that places terrain becomes a mesh shader that compiles and has the same functions")
    @ValueSource(strings = {
            "sodium:blocks/block_layer_opaque.vsh",
            "sodium:blocks/block_layer_opaque.vsh USE_FOG",
            "litelights:sodium/block_layer_opaque.vsh LITELIGHTS_SODIUM_CAMERA_OFFSET",
            "litelights:sodium/block_layer_opaque.vsh USE_FOG LITELIGHTS_SODIUM_CAMERA_OFFSET LITE_TERRAIN_LITELIGHTS LITE_TERRAIN_SWAY LITE_TERRAIN_FOG",
            "vibrancy:sky_light/render.vsh TERRAIN",
            "vibrancy:raytraced_light/render.vsh TERRAIN",
            "vibrancy:lamps_together/render.vsh TERRAIN",
            "vibrancy:subtle_light/render.vsh TERRAIN"})
    void convertsTerrainShaders(String shaderAndDefines) throws Exception {
        String[] parts = shaderAndDefines.split(" ");
        String vertexShader = preprocess(parts[0], Arrays.copyOfRange(parts, 1, parts.length));
        String mesh = generate(vertexShader);
        compile(shaderAndDefines, mesh);

        // one source: apart from the declarations at the top, all code is that of the vertex shader
        String meshWithoutSpaces = mesh.replaceAll("\\s+", "");
        int functions = 0;
        for (String statement : MeshShaderSource.split(vertexShader.replaceAll("(?m)^\\s*#.*$", ""))) {
            if (statement.endsWith("}")) {
                String expected = statement.replace("void main()", "void meshVertexMain()").replace("gl_Position", "meshPosition").replace("gl_VertexIndex", "meshVertexIndex");
                assertTrue(meshWithoutSpaces.contains(expected.replaceAll("\\s+", "")), "another version of " + statement);
                functions++;
            }
        }
        assertTrue(functions > 1);
    }

    @Test
    @DisplayName("inputs, outputs and uniforms go where the vertex shader had them")
    void keepsTheInterface() throws Exception {
        String mesh = generate("""
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                #line 3
                layout(std140) uniform First { mat4 matrix; };
                uniform sampler2D second;
                layout(push_constant) uniform Constants { vec4 offset; };
                layout(location = 1) in vec4 colour;
                layout(location = 4) flat out vec4 v_colour;
                const float SCALES[2] = float[](1.0, 2.0);
                void main() { v_colour = colour * texture(second, vec2(0.5)); gl_Position = matrix * offset * SCALES[1]; }
                """);
        compile("interface", mesh);
        assertTrue(mesh.contains("layout(std140, set = 0, binding = 0) uniform First"), mesh);
        assertTrue(mesh.contains("layout(set = 0, binding = 1) uniform sampler2D second;"), mesh);
        assertTrue(mesh.contains("layout(push_constant) uniform Constants"), mesh);
        assertTrue(mesh.contains("layout(location = 4) flat out vec4 meshOut_v_colour[128];"), mesh);
        assertTrue(mesh.contains("colour = unpackUnorm4x8(meshVertexWords[first + 2u]);"), mesh);
        assertTrue(mesh.contains("meshOut_v_colour[target] = v_colour;"), mesh);
        assertFalse(mesh.contains("#line"));
    }

    @Test
    @DisplayName("a shader that needs something a mesh shader doesn't have is refused with the reason")
    void refusesWhatItCannotDo() {
        assertRefused("uses gl_InstanceIndex", "void main() { gl_Position = vec4(gl_InstanceIndex); }");
        assertRefused("not in the vertex format", "layout(location = 0) in vec3 position; void main() { gl_Position = vec4(position, 1.0); }");
        assertRefused("input or output", "out vec3 colour; void main() { colour = vec3(1.0); }");
        assertRefused("the name meshPosition", "vec4 meshPosition; void main() { gl_Position = meshPosition; }");
        assertRefused("braces", "void main() { } }");
        assertRefused("in the middle", "void main() { ");
    }

    private static void assertRefused(String reason, String shader) {
        var problem = assertThrows(MeshShaderSource.Unsupported.class, () -> generate(shader));
        assertTrue(problem.getMessage().contains(reason), problem.getMessage());
    }

    @Test
    @DisplayName("a brace of a block or a list doesn't end a declaration")
    void splitsStatements() throws Exception {
        assertEquals(List.of("uniform A { int b; };", "const int C[2] = int[2](1, 2);", "struct D { int e; };", "int f() { if (true) { return 1; } return 2; }"),
                MeshShaderSource.split("uniform A { int b; }; const int C[2] = int[2](1, 2); struct D { int e; }; int f() { if (true) { return 1; } return 2; }\n"));
    }
}
