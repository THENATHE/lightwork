package com.thenathe.lightwork.engine.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;

/**
 * Makes shader modules of kinds the game doesn't know, with the compiler it brings along. The sources are in this mod's jar
 * and not in a resource pack, as they have to fit the code that fills their buffers.
 */
public final class ShaderCompiler {
    private ShaderCompiler() {
    }

    /** {@code path} is below {@code assets/lightwork/shaders/}. */
    public static String read(String path) {
        try (InputStream stream = ShaderCompiler.class.getResourceAsStream("/assets/lightwork/shaders/" + path)) {
            if (stream == null) {
                throw new IllegalStateException("There is no shader " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException problem) {
            throw new UncheckedIOException(problem);
        }
    }

    /** {@code kind} is one of Shaderc's, such as {@link Shaderc#shaderc_compute_shader}. The caller destroys the module. */
    public static long createModule(VulkanDevice device, String name, int kind, String source) {
        return createModule(device, name, kind, source, true);
    }

    /** Without {@code isOptimized} the calculations stay as they are written, as in the game's own shaders. */
    public static long createModule(VulkanDevice device, String name, int kind, String source, boolean isOptimized) {
        long result = compile(name, kind, source, isOptimized);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer code = Shaderc.shaderc_result_get_bytes(result);
            LongBuffer module = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateShaderModule(device.vkDevice(), VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(code), null, module),
                    "make the shader " + name);
            return module.get(0);
        } finally {
            Shaderc.shaderc_result_release(result);
        }
    }

    /**
     * The source with its includes and defines worked in, as the compiler would see it. {@code options} are the caller's, who
     * releases them.
     */
    public static String preprocess(String name, int kind, String source, long options) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        try {
            long result = run(source, name, (text, file, entryPoint) -> Shaderc.shaderc_compile_into_preprocessed_text(compiler, text, kind, file, entryPoint, options));
            try {
                if (Shaderc.shaderc_result_get_compilation_status(result) != Shaderc.shaderc_compilation_status_success) {
                    throw new IllegalStateException("The shader " + name + " can't be read: " + Shaderc.shaderc_result_get_error_message(result));
                }
                return StandardCharsets.UTF_8.decode(Shaderc.shaderc_result_get_bytes(result)).toString();
            } finally {
                Shaderc.shaderc_result_release(result);
            }
        } finally {
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    private interface Step {
        long run(ByteBuffer source, ByteBuffer name, ByteBuffer entryPoint);
    }

    /** A terrain shader with everything it includes is larger than LWJGL's stack, where its own versions for text put it. */
    private static long run(String source, String name, Step step) {
        ByteBuffer text = MemoryUtil.memUTF8(source, false);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return step.run(text, stack.UTF8(name), stack.UTF8("main"));
        } finally {
            MemoryUtil.memFree(text);
        }
    }

    /** The caller releases the result. Throws with the compiler's messages if the source is wrong. */
    public static long compile(String name, int kind, String source, boolean isOptimized) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        try {
            Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2);
            Shaderc.shaderc_compile_options_set_optimization_level(options,
                    isOptimized ? Shaderc.shaderc_optimization_level_performance : Shaderc.shaderc_optimization_level_zero);
            long result = run(source, name, (text, file, entryPoint) -> Shaderc.shaderc_compile_into_spv(compiler, text, kind, file, entryPoint, options));
            if (Shaderc.shaderc_result_get_compilation_status(result) != Shaderc.shaderc_compilation_status_success) {
                String messages = Shaderc.shaderc_result_get_error_message(result);
                Shaderc.shaderc_result_release(result);
                throw new IllegalStateException("The shader " + name + " doesn't compile: " + messages);
            }
            return result;
        } finally {
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }
}
