package com.thenathe.vibrancyvulkanized.ambient;

/**
 * Both arrays are laid out like an {@link AmbientTile}. Null if there is nothing new. {@code brightest} is the bounced light
 * that a full byte stands for.
 */
record AmbientResult(long section, byte[] levels, byte[] bounce, float brightest) {
}
