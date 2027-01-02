package com.thenathe.lightwork.lighting.render;

/** Where the shader that adds up all lamps finds out whether a lamp is seen from a pixel ({@code lamps_together_surface.glsl}). */
enum LampShadows {
    /** In what {@link LampRays} found for the whole screen before. */
    ANSWERS("_answers"),
    /** The same, and what it found around the pixel as well ("Soften torch shadow edges"). */
    SOFTENED_ANSWERS("_answers_soft"),
    /** The two again where hardware rays were among those, which stained glass on the way gives a colour. */
    TINTED_ANSWERS("_answers_tinted"),
    SOFTENED_TINTED_ANSWERS("_answers_soft_tinted"),
    /** From a ray of its own through the block grid to each lamp, for what the pass over the screen doesn't have. */
    GRID_RAYS(""),
    /** From a hardware ray to each lamp that has those, and through the block grid to all others. */
    HARDWARE_RAYS("_traced");

    /** For the names of pipelines. */
    final String suffix;

    LampShadows(String suffix) {
        this.suffix = suffix;
    }

    static LampShadows answers(boolean softens, boolean areTinted) {
        if (areTinted) {
            return softens ? SOFTENED_TINTED_ANSWERS : TINTED_ANSWERS;
        }

        return softens ? SOFTENED_ANSWERS : ANSWERS;
    }

    boolean areAnswers() {
        return this != GRID_RAYS && this != HARDWARE_RAYS;
    }

    boolean areSoftened() {
        return this == SOFTENED_ANSWERS || this == SOFTENED_TINTED_ANSWERS;
    }

    boolean areTinted() {
        return this == TINTED_ANSWERS || this == SOFTENED_TINTED_ANSWERS;
    }
}
