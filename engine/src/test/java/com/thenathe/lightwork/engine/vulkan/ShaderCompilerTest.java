package com.thenathe.lightwork.engine.vulkan;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.util.shaderc.Shaderc;

/** With the compiler that comes with the game. */
class ShaderCompilerTest {
    @Test
    @DisplayName("the shader that puts mobs where they are compiles")
    void compilesPoses() {
        Shaderc.shaderc_result_release(ShaderCompiler.compile("pose.comp", Shaderc.shaderc_compute_shader, ShaderCompiler.read("entity/pose.comp"), true));
    }

    @Test
    @DisplayName("a mistake in a shader is an error with the compiler's message")
    void reportsMistakes() {
        var problem = assertThrows(IllegalStateException.class,
                () -> ShaderCompiler.compile("broken", Shaderc.shaderc_fragment_shader, "#version 460\nvoid main() { nothing(); }", true));
        assertTrue(problem.getMessage().contains("nothing"), problem.getMessage());
        assertThrows(IllegalStateException.class, () -> ShaderCompiler.read("entity/gone.frag"));
    }
}
