package com.thenathe.lightwork.engine.server.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PartialDataTest {
    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static void save(ValueOutput output) {
        output.putInt("a", 1);
        output.putString("b", "two");
        output.store("c", Codec.INT.fieldOf("x").codec(), 3);
        output.storeNullable("nothing", Codec.INT, null);
        output.store(Codec.INT.fieldOf("unnamed"), 5);
        ValueOutput child = output.child("child");
        child.putInt("a", 6);
        child.store(Codec.INT.fieldOf("b"), 7);
        child.child("deep").putBoolean("a", true);
        ValueOutput.ValueOutputList children = output.childrenList("children");
        children.addChild().putInt("a", 8);
        children.addChild().putInt("a", 9);
        children.discardLast();
        ValueOutput.ValueOutputList none = output.childrenList("none");
        none.addChild();
        none.discardLast();
        if (none.isEmpty()) {
            output.discard("none");
        }
        ValueOutput.TypedOutputList<Integer> list = output.list("list", Codec.INT);
        list.add(10);
        output.putInt("isEmpty", output.isEmpty() || list.isEmpty() || children.isEmpty() || child.isEmpty() ? 1 : 0);
    }

    private static CompoundTag read(String... names) {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        save(names.length == 0 ? output : new SelectiveOutput(output, Set.of(names)));
        return output.buildResult();
    }

    @Test
    @DisplayName("each field is the same as when all of them are read")
    void sameFields() {
        CompoundTag all = read();
        for (String name : new String[] {"a", "b", "c", "nothing", "unnamed", "child", "children", "none", "list", "isEmpty", "x", "deep"}) {
            assertEquals(all.get(name), read(name).get(name), name);
        }
        assertEquals(all.get("a"), read("a", "list").get("a"));
        assertEquals(all.get("list"), read("a", "list").get("list"));
    }

    @Test
    @DisplayName("nothing else is there, apart from what was stored without a name")
    void leavesOutTheOthers() throws CommandSyntaxException {
        assertEquals(TagParser.parseCompoundFully("{a:1,unnamed:5}"), read("a"));
        assertEquals(TagParser.parseCompoundFully("{unnamed:5}"), read("deep"));
    }

    @Test
    @DisplayName("a path is read by its first name, if it has one")
    void firstName() throws CommandSyntaxException {
        assertEquals("Pos", PartialData.firstName(NbtPathArgument.NbtPath.of("Pos[1]")));
        assertEquals("Items", PartialData.firstName(NbtPathArgument.NbtPath.of("Items[{Slot:1b}].id")));
        assertEquals("a b.c", PartialData.firstName(NbtPathArgument.NbtPath.of("\"a b.c\".d")));
        assertEquals("a\"b", PartialData.firstName(NbtPathArgument.NbtPath.of("'a\"b'")));
        assertEquals("data", PartialData.firstName(NbtPathArgument.NbtPath.of("data{x:1}.y")));
        assertEquals("minecraft:x", PartialData.firstName(NbtPathArgument.NbtPath.of("minecraft:x")));
        assertNull(PartialData.firstName(NbtPathArgument.NbtPath.of("{OnGround:1b}")));
        assertNull(PartialData.firstName(NbtPathArgument.NbtPath.of("{OnGround:1b}.Pos")));
    }

    @Test
    @DisplayName("data with fields missing can't be given to anything that saves or loads")
    void staysInside() {
        assertFalse(CompoundTag.class.isAssignableFrom(PartialData.class));
        assertEquals(Object.class, PartialData.class.getSuperclass());
        for (Method method : PartialData.class.getDeclaredMethods()) {
            if (!Modifier.isPrivate(method.getModifiers()) && !method.isSynthetic()) {
                assertFalse(CompoundTag.class.isAssignableFrom(method.getReturnType()), method.toString());
            }
        }
        assertTrue(Arrays.stream(PartialData.class.getDeclaredFields()).filter(field -> field.getType() == CompoundTag.class)
                .allMatch(field -> Modifier.isPrivate(field.getModifiers())));
        assertTrue(Stream.of(PartialData.class.getDeclaredConstructors()).map(Executable::getModifiers).allMatch(Modifier::isPrivate));
    }
}
