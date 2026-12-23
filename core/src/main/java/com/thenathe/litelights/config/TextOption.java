package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.function.UnaryOperator;

/** A line the player types, such as a list of mobs or of distances. */
public final class TextOption extends Option<String> {
    private final UnaryOperator<String> tidied;

    private TextOption(Builder builder) {
        super(builder);
        this.tidied = builder.tidied;
        checkDefault();
    }

    public static Builder builder(String id, String defaultValue) {
        return new Builder(id, defaultValue);
    }

    @Override
    protected String normalize(String candidate) {
        return tidied.apply(candidate.strip());
    }

    @Override
    protected String read(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return element.getAsString();
        }
        throw new IllegalArgumentException("not a text: " + element);
    }

    @Override
    protected JsonElement write(String stored) {
        return new JsonPrimitive(stored);
    }

    public static final class Builder extends Option.Builder<String, TextOption, Builder> {
        private UnaryOperator<String> tidied = UnaryOperator.identity();

        private Builder(String id, String defaultValue) {
            super(id, defaultValue);
        }

        /** What a typed line becomes before it is set. */
        public Builder tidied(UnaryOperator<String> rule) {
            this.tidied = rule;
            return this;
        }

        @Override
        public TextOption build() {
            return new TextOption(this);
        }
    }
}
