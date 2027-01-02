package com.thenathe.lightwork.engine.server.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Turns away the fields that nobody asked for before they are encoded. Only the outermost names are looked at, so what is
 * let through is complete. Several values stored without a name are always let through, as they may have any names.
 */
final class SelectiveOutput implements ValueOutput {
    private final ValueOutput output;
    private final Set<String> names;
    private boolean hasSkipped;

    SelectiveOutput(ValueOutput output, Set<String> names) {
        this.output = output;
        this.names = names;
    }

    private boolean isWanted(String name) {
        boolean isWanted = names.contains(name);
        hasSkipped |= !isWanted;
        return isWanted;
    }

    @Override
    public <T> void store(String name, Codec<T> codec, T value) {
        if (isWanted(name)) {
            output.store(name, codec, value);
        }
    }

    @Override
    public <T> void storeNullable(String name, Codec<T> codec, @Nullable T value) {
        if (value != null && isWanted(name)) {
            output.store(name, codec, value);
        }
    }

    @Override
    @Deprecated
    public <T> void store(MapCodec<T> codec, T value) {
        output.store(codec, value);
    }

    @Override
    public void putBoolean(String name, boolean value) {
        if (isWanted(name)) {
            output.putBoolean(name, value);
        }
    }

    @Override
    public void putByte(String name, byte value) {
        if (isWanted(name)) {
            output.putByte(name, value);
        }
    }

    @Override
    public void putShort(String name, short value) {
        if (isWanted(name)) {
            output.putShort(name, value);
        }
    }

    @Override
    public void putInt(String name, int value) {
        if (isWanted(name)) {
            output.putInt(name, value);
        }
    }

    @Override
    public void putLong(String name, long value) {
        if (isWanted(name)) {
            output.putLong(name, value);
        }
    }

    @Override
    public void putFloat(String name, float value) {
        if (isWanted(name)) {
            output.putFloat(name, value);
        }
    }

    @Override
    public void putDouble(String name, double value) {
        if (isWanted(name)) {
            output.putDouble(name, value);
        }
    }

    @Override
    public void putString(String name, String value) {
        if (isWanted(name)) {
            output.putString(name, value);
        }
    }

    @Override
    public void putIntArray(String name, int[] value) {
        if (isWanted(name)) {
            output.putIntArray(name, value);
        }
    }

    @Override
    public ValueOutput child(String name) {
        return isWanted(name) ? output.child(name) : new SkippedOutput();
    }

    @Override
    public ValueOutputList childrenList(String name) {
        return isWanted(name) ? output.childrenList(name) : new SkippedOutput.Children();
    }

    @Override
    public <T> TypedOutputList<T> list(String name, Codec<T> codec) {
        return isWanted(name) ? output.list(name, codec) : new SkippedOutput.Values<>();
    }

    @Override
    public void discard(String name) {
        output.discard(name);
    }

    /** Whoever asks has to hear about the fields that were turned away as well. */
    @Override
    public boolean isEmpty() {
        return !hasSkipped && output.isEmpty();
    }
}
