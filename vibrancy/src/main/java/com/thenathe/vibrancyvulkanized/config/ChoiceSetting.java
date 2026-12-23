package com.thenathe.vibrancyvulkanized.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** One of a few values. */
public final class ChoiceSetting<T> extends Setting<T> {
    private final List<T> values;
    private final Function<T, JsonPrimitive> write;

    public ChoiceSetting(
            String id,
            SettingCategory category,
            List<T> values,
            Function<T, JsonPrimitive> write,
            Supplier<T> getter,
            Consumer<T> setter
    ) {
        super(id, category, getter, setter);
        this.values = values;
        this.write = write;
    }

    /** Written in lower case. */
    public static <E extends Enum<E>> ChoiceSetting<E> ofEnum(String id, SettingCategory category, Class<E> type, Supplier<E> getter, Consumer<E> setter) {
        return new ChoiceSetting<>(
                id,
                category,
                List.of(type.getEnumConstants()),
                value -> new JsonPrimitive(nameOf(value)),
                getter,
                setter
        );
    }

    private static String nameOf(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    public List<T> getValues() {
        return values;
    }

    @Override
    public @Nullable T parse(JsonElement json) {
        for (T value : values) {
            if (write.apply(value).equals(json)) {
                return value;
            }
        }

        return null;
    }

    @Override
    public JsonElement toJson(T value) {
        return write.apply(value);
    }
}
