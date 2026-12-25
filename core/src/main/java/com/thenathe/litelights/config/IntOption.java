package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * A whole number between {@code min} and {@code max}, moving in steps of {@code step} from
 * {@code min}. Shown as a slider, or as buttons when it has three values or fewer, or as a field the
 * player types into when built with {@link Builder#typed}.
 */
public final class IntOption extends Option<Integer> {
    private final int min;
    private final int max;
    private final int step;
    private final ValueFormat format;
    private final @Nullable NamedStep lowestStep;
    private final @Nullable Supplier<Component> lowestLabel;
    private final IntUnaryOperator typedRounding;

    private IntOption(Builder builder) {
        super(builder);
        if (builder.min > builder.max || builder.step < 1) {
            throw new IllegalArgumentException(builder.toString());
        }
        this.min = builder.min;
        this.max = builder.max;
        this.step = builder.step;
        this.format = builder.format;
        this.lowestStep = builder.lowestStep;
        this.lowestLabel = builder.lowestLabel;
        this.typedRounding = builder.typedRounding;
        checkDefault();
    }

    public static Builder builder(String id, int defaultValue, int min, int max, int step) {
        return new Builder(id, defaultValue, min, max, step);
    }

    /**
     * A slider whose lowest step, one below {@code min}, has a name instead of a number ("Same as
     * Torch brightness"), and starts there. It is saved as {@link NamedStep#savedAs()}.
     */
    public static Builder startingAt(NamedStep lowest, String id, int min, int max, int step) {
        int named = min - step;
        Builder builder = new Builder(id, named, named, max, step);
        builder.lowestStep = lowest;
        return builder;
    }

    /** The lowest value, which is the named step where there is one. */
    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public int step() {
        return step;
    }

    public ValueFormat format() {
        return format;
    }

    /** The name of the lowest step, or null when it is a number as the others are. */
    public @Nullable NamedStep lowestStep() {
        return lowestStep;
    }

    /** How the named lowest step reads, with what it comes to right now where that is known. */
    public Component lowestLabel() {
        return lowestLabel != null ? lowestLabel.get() : Component.translatable(lowestStep.labelKey());
    }

    /** Whether this value is the named lowest step. */
    public boolean isNamed(int candidate) {
        return lowestStep != null && candidate == min;
    }

    /** The value as a primitive, for hot paths. */
    public int value() {
        return get();
    }

    /** Whether the screen shows a field to type the number into instead of a slider. */
    public boolean typed() {
        return typedRounding != null;
    }

    /** What a typed number becomes before it is set (only for {@link #typed()} options). */
    public int roundTyped(int typed) {
        return typedRounding == null ? typed : typedRounding.applyAsInt(typed);
    }

    /** How many values the option can take. */
    public int valueCount() {
        return (max - min) / step + 1;
    }

    @Override
    protected Integer normalize(Integer candidate) {
        int clamped = Math.clamp(candidate, min, max);
        int steps = Math.round((clamped - min) / (float) step);
        return Math.min(max, min + steps * step);
    }

    @Override
    protected Integer read(JsonElement element) {
        if (lowestStep != null && lowestStep.isSavedAs(element)) {
            return min;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            double number = element.getAsDouble();
            if (Double.isFinite(number)) {
                int whole = (int) Math.round(Math.clamp(number, Integer.MIN_VALUE, Integer.MAX_VALUE));
                // a number is never the named step, only its word is
                return lowestStep == null ? whole : Math.max(whole, min + step);
            }
        }
        throw new IllegalArgumentException("not a number: " + element);
    }

    @Override
    protected JsonElement write(Integer stored) {
        return isNamed(stored) ? new JsonPrimitive(lowestStep.savedAs()) : new JsonPrimitive(stored);
    }

    public static final class Builder extends Option.Builder<Integer, IntOption, Builder> {
        private final int min;
        private final int max;
        private final int step;
        private NamedStep lowestStep;
        private Supplier<Component> lowestLabel;
        private ValueFormat format = ValueFormat.PLAIN;
        private IntUnaryOperator typedRounding;

        private Builder(String id, int defaultValue, int min, int max, int step) {
            super(id, defaultValue);
            this.min = min;
            this.max = max;
            this.step = step;
        }

        public Builder format(ValueFormat format) {
            this.format = format;
            return this;
        }

        /** Has the named lowest step read as this gives it, asked for whenever the row is drawn. */
        public Builder lowestLabel(Supplier<Component> label) {
            this.lowestLabel = label;
            return this;
        }

        /**
         * Shows a field the player types the number into. What they type goes through
         * {@code rounding} when they leave the field, and the field then shows the result.
         */
        public Builder typed(IntUnaryOperator rounding) {
            this.typedRounding = rounding;
            return this;
        }

        @Override
        public IntOption build() {
            return new IntOption(this);
        }

        @Override
        public String toString() {
            return "IntOption.Builder[min=" + min + ", max=" + max + ", step=" + step + "]";
        }
    }
}
