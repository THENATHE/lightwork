package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.classfile.Annotation;
import java.lang.classfile.AnnotationElement;
import java.lang.classfile.ClassBuilder;
import java.lang.classfile.ClassFile;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.invoke.MethodHandles;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

class CompilerModsTest {
    @Test
    @DisplayName("The mixins in a class are told by the methods they put there")
    void findsMixins() throws IllegalAccessException {
        assertEquals(Set.of("one.mod.CompilerMixin", "another.mod.CompilerMixin"), CompilerMods.mixinsIn(mixed()));
        assertEquals(Set.of(), CompilerMods.mixinsIn(CompilerModsTest.class));
    }

    /** As a class of the game's is once Mixin is done with it. The annotation can't be written in a source file. */
    private static Class<?> mixed() throws IllegalAccessException {
        byte[] bytes = ClassFile.of().build(ClassDesc.of(CompilerModsTest.class.getPackageName(), "Mixed"), type -> {
            withMethod(type, "handler$one", "one.mod.CompilerMixin");
            withMethod(type, "another$one", "one.mod.CompilerMixin");
            withMethod(type, "handler$another", "another.mod.CompilerMixin");
            type.withMethodBody("own", ConstantDescs.MTD_void, ClassFile.ACC_STATIC, CodeBuilder::return_);
        });
        return MethodHandles.lookup().defineClass(bytes);
    }

    private static void withMethod(ClassBuilder type, String name, String mixin) {
        Annotation merged = Annotation.of(ClassDesc.of(MixinMerged.class.getName()),
                AnnotationElement.ofString("mixin", mixin), AnnotationElement.ofInt("priority", 1000));
        type.withMethod(name, ConstantDescs.MTD_void, ClassFile.ACC_STATIC, method -> method
                .with(RuntimeVisibleAnnotationsAttribute.of(merged))
                .withCode(CodeBuilder::return_));
    }
}
