package com.thenathe.lightwork.engine.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * One value in the engine's part of {@code config/lightwork.json}. It uses nothing of the game, so it is the same on a dedicated server, and
 * {@link #type} tells a settings screen what kind of control it needs.
 *
 * <p>Its label is the translation of {@link #labelKey}, with {@code .description} for the tooltip.
 */
public final class Setting<T> {
    /** How values are stored, checked and shown. */
    public sealed interface Type<T> permits Toggle, Choice, Whole, Text {
        /** Throws IllegalArgumentException for something that isn't a value of this type. */
        T read(JsonElement stored);

        JsonElement write(T value);

        /** The closest value that is allowed. */
        default T fit(T value) {
            return value;
        }
    }

    public record Toggle() implements Type<Boolean> {
        @Override
        public Boolean read(JsonElement stored) {
            if (stored instanceof JsonPrimitive primitive && primitive.isBoolean()) {
                return primitive.getAsBoolean();
            }
            throw new IllegalArgumentException("not true or false: " + stored);
        }

        @Override
        public JsonElement write(Boolean value) {
            return new JsonPrimitive(value);
        }
    }

    /** One of {@code options}, stored by its name in lower case. */
    public record Choice<E extends Enum<E>>(List<E> options) implements Type<E> {
        @Override
        public E read(JsonElement stored) {
            if (stored instanceof JsonPrimitive primitive && primitive.isString()) {
                for (E option : options) {
                    if (storedName(option).equals(primitive.getAsString().trim().toLowerCase(Locale.ROOT))) {
                        return option;
                    }
                }
            }
            throw new IllegalArgumentException("not one of " + options.stream().map(Setting::storedName).toList() + ": " + stored);
        }

        @Override
        public JsonElement write(E value) {
            return new JsonPrimitive(storedName(value));
        }

        @Override
        public E fit(E value) {
            if (!options.contains(value)) {
                throw new IllegalArgumentException(value + " is not one of " + options);
            }
            return value;
        }
    }

    /** A whole number from {@code min} to {@code max}, in steps from {@code min}. */
    public record Whole(int min, int max, int step) implements Type<Integer> {
        @Override
        public Integer read(JsonElement stored) {
            if (stored instanceof JsonPrimitive primitive && primitive.isNumber()) {
                return (int) Math.clamp(Math.round(primitive.getAsDouble()), min, max);
            }
            throw new IllegalArgumentException("not a number: " + stored);
        }

        @Override
        public JsonElement write(Integer value) {
            return new JsonPrimitive(value);
        }

        @Override
        public Integer fit(Integer value) {
            int steps = Math.round((Math.clamp(value, min, max) - min) / (float) step);
            return Math.min(min + steps * step, max);
        }
    }

    public record Text() implements Type<String> {
        @Override
        public String read(JsonElement stored) {
            if (stored instanceof JsonPrimitive primitive && primitive.isString()) {
                return primitive.getAsString();
            }
            throw new IllegalArgumentException("not a text: " + stored);
        }

        @Override
        public JsonElement write(String value) {
            return new JsonPrimitive(value);
        }
    }

    private final String id;
    private final Type<T> type;
    private final T defaultValue;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private volatile T value;
    private volatile boolean isChosen;
    /** Tells the store that there is something to save, which picking the default is as well. */
    private volatile Runnable unsaved = () -> {
    };

    private Setting(String id, Type<T> type, T defaultValue) {
        this.id = id;
        this.type = type;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        if (!type.fit(defaultValue).equals(defaultValue)) {
            throw new IllegalArgumentException(id + ": the default " + defaultValue + " is not allowed");
        }
    }

    public static Setting<Boolean> toggle(String id, boolean defaultValue) {
        return new Setting<>(id, new Toggle(), defaultValue);
    }

    public static <E extends Enum<E>> Setting<E> choice(String id, E defaultValue) {
        return choice(id, List.of(defaultValue.getDeclaringClass().getEnumConstants()), defaultValue);
    }

    public static <E extends Enum<E>> Setting<E> choice(String id, List<E> options, E defaultValue) {
        return new Setting<>(id, new Choice<>(List.copyOf(options)), defaultValue);
    }

    public static Setting<Integer> whole(String id, int defaultValue, int min, int max, int step) {
        return new Setting<>(id, new Whole(min, max, step), defaultValue);
    }

    public static Setting<String> text(String id, String defaultValue) {
        return new Setting<>(id, new Text(), defaultValue);
    }

    static String storedName(Enum<?> option) {
        return option.name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return id;
    }

    public Type<T> type() {
        return type;
    }

    public String labelKey() {
        return "lightwork.engine.setting." + id;
    }

    public String descriptionKey() {
        return labelKey() + ".description";
    }

    /** The translation key of one option of a {@link Choice}. The three of {@link Switch} read the same on every row. */
    public String optionKey(Enum<?> option) {
        return (option instanceof Switch ? "lightwork.engine.switch" : labelKey()) + "." + storedName(option);
    }

    public T defaultValue() {
        return defaultValue;
    }

    /** Safe on every thread. */
    public T get() {
        return value;
    }

    /**
     * Whether the player picked the value, even one equal to the default. Only such values are saved, so that a row nobody
     * touched follows its default when a later version changes it.
     */
    public boolean isChosen() {
        return isChosen;
    }

    /** Listeners run on this thread, and only if the value is another one. Saving is up to the caller, see {@link SettingsStore#save}. */
    public void set(T newValue) {
        change(type.fit(newValue), true);
    }

    /** Back to the default, and following it from now on. */
    public void reset() {
        change(defaultValue, false);
    }

    private void change(T newValue, boolean isNowChosen) {
        boolean isOther = !Objects.equals(value, newValue);
        if (isOther || isChosen != isNowChosen) {
            isChosen = isNowChosen;
            value = newValue;
            unsaved.run();
        }
        if (isOther) {
            listeners.forEach(Runnable::run);
        }
    }

    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    void whenUnsaved(Runnable listener) {
        unsaved = listener;
    }

    void load(JsonElement stored) {
        set(type.read(stored));
    }

    JsonElement stored() {
        return type.write(value);
    }

    @Override
    public String toString() {
        return id + "=" + value;
    }
}
