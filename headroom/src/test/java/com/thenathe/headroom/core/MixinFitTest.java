package com.thenathe.headroom.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** With the real mixins and the game's own classes, as they are and as another version might have them. */
class MixinFitTest {
    private static final String SIGN_MIXIN = RowMixinPlugin.MIXIN_ROOT + "client.SignTextMixin";
    private static final String PASS_MIXIN = RowMixinPlugin.MIXIN_ROOT + "profiler.RenderPassMixin";
    private final FakeMods classes = new FakeMods(Path.of(""));

    private String findProblemAfter(String mixin, Consumer<ClassNode> change) {
        return MixinFit.findProblem(mixin, name -> {
            ClassNode node = classes.readClass(name);
            if (node != null && !name.equals(mixin)) {
                change.accept(node);
            }
            return node;
        });
    }

    @ParameterizedTest
    @DisplayName("every mixin fits the game it is built for")
    @ValueSource(strings = {"client.SignTextMixin", "profiler.FrameMixin", "profiler.RenderPassMixin", "vulkan.VulkanFeatureSetsMixin", "debugscreen.PerformanceImpactorsMixin",
            "meshterrain.DefaultChunkRendererAccessor", "meshterrain.DefaultChunkRendererMixin", "meshterrain.FrontendRenderPassMixin",
            "meshterrain.GlslCompilerAccessor", "meshterrain.MultiDrawBatchMixin", "meshterrain.PipelineBuilderMixin",
            "meshterrain.RenderRegionMixin", "meshterrain.VulkanConstMixin", "meshterrain.VulkanDeviceMixin",
            "meshterrain.VulkanRenderPassMixin", "meshterrain.VulkanRenderPipelineMixin"})
    void fits(String mixin) {
        assertNull(MixinFit.findProblem(RowMixinPlugin.MIXIN_ROOT + mixin, classes::readClass));
    }

    @Test
    @DisplayName("a missing class, method, call or field is noticed")
    void noticesChanges() {
        assertEquals("there is no class net.minecraft.client.renderer.blockentity.AbstractSignRenderer",
                MixinFit.findProblem(SIGN_MIXIN, name -> name.equals(SIGN_MIXIN) ? classes.readClass(name) : null));
        assertEquals("there is no method submitSignText in net/minecraft/client/renderer/blockentity/AbstractSignRenderer",
                findProblemAfter(SIGN_MIXIN, target -> target.methods.removeIf(method -> method.name.equals("submitSignText"))));
        assertNotNull(findProblemAfter(SIGN_MIXIN, target -> target.methods.forEach(method -> method.instructions.forEach(instruction -> {
            if (instruction instanceof MethodInsnNode call && call.name.equals("submitText")) {
                call.name = "submitLine";
            }
        }))));
        assertEquals("there is no field anyDescriptorDirty in com/mojang/renderpearl/backend/vulkan/VulkanRenderPass",
                findProblemAfter(PASS_MIXIN, target -> target.fields.removeIf(field -> field.name.equals("anyDescriptorDirty"))));
    }

    @Test
    @DisplayName("a mixin that can't be read is a problem and no crash")
    void survivesBrokenJars() {
        assertNotNull(MixinFit.findProblem(SIGN_MIXIN, name -> {
            throw new IOException("broken jar");
        }));
        assertNotNull(MixinFit.findProblem("com.thenathe.headroom.mixin.Gone", classes::readClass));
    }
}
