package com.thenathe.headroom.meshterrain;

import org.jspecify.annotations.Nullable;

/**
 * The faces of one section and terrain pass in groups of up to {@link MeshletBuilder#QUADS}, in the order Sodium has them.
 *
 * @param words {@link MeshletBuilder#WORDS} for each group, which {@code terrain.task} and {@code terrain.mesh} read
 * @param segments for each run of faces in one direction: the number of groups up to its end, and Sodium's number of the direction
 * @param textures the middle of each face's texture, for as long as nobody knows which textures move, otherwise null
 */
public record Meshlets(int[] words, int quadCount, int[] segments, int @Nullable [] textures) {
    int count() {
        return words.length / MeshletBuilder.WORDS;
    }
}
