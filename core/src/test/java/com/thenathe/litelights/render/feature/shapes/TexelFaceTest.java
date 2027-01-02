package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TexelFaceTest {
    private static final float INSET = 0.02F;

    /** With texels a pixel wide. */
    private static TexelFace face(String... rows) {
        float across = rows[0].length();
        float down = rows.length;
        Vector3f[] corners = {new Vector3f(), new Vector3f(across, 0, 0), new Vector3f(across, down, 0), new Vector3f(0, down, 0)};
        return new TexelFace(corners, new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new Vector3f(0, 0, 1), TexelMaskTest.of(rows));
    }

    /** Every end of a wall meets another one, or somebody sees in between them. */
    @ParameterizedTest
    @ValueSource(strings = {
        ".../.#./...", // alone
        "..../.##./.#../....", // an inner corner
        "..../.#../..#./....", // touching with a corner
        "..../..#./.#../....",
        "...../.#.#./..#../.#.#./....."
    })
    void wallsMeet(String picture) {
        TexelFace face = face(picture.split("/"));
        List<Vector3f> ends = new ArrayList<>();
        face.forEachWall(TexelFace.ALWAYS_OPEN, wall -> {
            ends.add(face.placeInside(wall, false, INSET));
            ends.add(face.placeInside(wall, true, INSET));
        });
        assertTrue(ends.size() >= 8);
        for (Vector3f end : ends) {
            assertEquals(2, ends.stream().filter(other -> other.distance(end) < 1.0E-4F).count(), () -> "at " + end);
        }
    }

    /** From both sides of the corner the walls of one texel reach those of the other, or somebody sees through between the two. */
    @Test
    void nothingIsSeenBetweenTexelsThatTouchWithACorner() {
        TexelFace face = face("....", ".#..", "..#.", "....");
        TexelFace.Wall rightOfFirst = new TexelFace.Wall(1, 1, 2, true, true);
        TexelFace.Wall topOfSecond = new TexelFace.Wall(2, 2, 3, false, false);
        TexelFace.Wall bottomOfFirst = new TexelFace.Wall(1, 1, 2, false, true);
        TexelFace.Wall leftOfSecond = new TexelFace.Wall(2, 2, 3, true, false);
        assertEquals(0.0F, face.placeInside(rightOfFirst, true, INSET).distance(face.placeInside(topOfSecond, false, INSET)), 1.0E-4F);
        assertEquals(0.0F, face.placeInside(bottomOfFirst, true, INSET).distance(face.placeInside(leftOfSecond, false, INSET)), 1.0E-4F);
    }
}
