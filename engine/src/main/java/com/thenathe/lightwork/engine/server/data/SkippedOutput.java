package com.thenathe.lightwork.engine.server.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Takes everything that belongs to a field nobody asked for, and keeps nothing but whether there was something. */
final class SkippedOutput implements ValueOutput {
    private boolean isEmpty = true;

    @Override
    public <T> void store(String name, Codec<T> codec, T value) {
        isEmpty = false;
    }

    @Override
    public <T> void storeNullable(String name, Codec<T> codec, @Nullable T value) {
        isEmpty &= value == null;
    }

    @Override
    @Deprecated
    public <T> void store(MapCodec<T> codec, T value) {
        isEmpty = false;
    }

    @Override
    public void putBoolean(String name, boolean value) {
        isEmpty = false;
    }

    @Override
    public void putByte(String name, byte value) {
        isEmpty = false;
    }

    @Override
    public void putShort(String name, short value) {
        isEmpty = false;
    }

    @Override
    public void putInt(String name, int value) {
        isEmpty = false;
    }

    @Override
    public void putLong(String name, long value) {
        isEmpty = false;
    }

    @Override
    public void putFloat(String name, float value) {
        isEmpty = false;
    }

    @Override
    public void putDouble(String name, double value) {
        isEmpty = false;
    }

    @Override
    public void putString(String name, String value) {
        isEmpty = false;
    }

    @Override
    public void putIntArray(String name, int[] value) {
        isEmpty = false;
    }

    @Override
    public ValueOutput child(String name) {
        isEmpty = false;
        return new SkippedOutput();
    }

    @Override
    public ValueOutputList childrenList(String name) {
        isEmpty = false;
        return new Children();
    }

    @Override
    public <T> TypedOutputList<T> list(String name, Codec<T> codec) {
        isEmpty = false;
        return new Values<>();
    }

    @Override
    public void discard(String name) {
    }

    @Override
    public boolean isEmpty() {
        return isEmpty;
    }

    static final class Children implements ValueOutputList {
        private int size;

        @Override
        public ValueOutput addChild() {
            size++;
            return new SkippedOutput();
        }

        @Override
        public void discardLast() {
            size--;
        }

        @Override
        public boolean isEmpty() {
            return size == 0;
        }
    }

    static final class Values<T> implements TypedOutputList<T> {
        private boolean isEmpty = true;

        @Override
        public void add(T value) {
            isEmpty = false;
        }

        @Override
        public boolean isEmpty() {
            return isEmpty;
        }
    }
}
