package com.thenathe.litelights.config;

import com.google.gson.JsonElement;

/**
 * The lowest step of a slider that reads as a text instead of a number: "Same as Torch brightness",
 * "Automatic". The file has {@code savedAs} for it, so the number it follows can change.
 */
public record NamedStep(String savedAs, String labelKey) {
    /** For a slider that takes another slider's value until the player gives it one of its own. */
    public static NamedStep follow(String labelKey) {
        return new NamedStep("follow", labelKey);
    }

    boolean isSavedAs(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() && savedAs.equals(element.getAsString());
    }
}
