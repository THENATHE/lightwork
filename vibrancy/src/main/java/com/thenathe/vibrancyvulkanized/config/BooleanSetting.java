package com.thenathe.vibrancyvulkanized.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String id, SettingCategory category, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        super(id, category, getter, setter);
    }

    @Override
    public @Nullable Boolean parse(JsonElement json) {
        if (json instanceof JsonPrimitive primitive && primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }

        return null;
    }

    @Override
    public JsonElement toJson(Boolean value) {
        return new JsonPrimitive(value);
    }
}
