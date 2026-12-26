package com.thenathe.litelights.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Which steps of the ray traced sunbeams a pixel takes in which frame. */
class SunbeamSpreadTest {
    private static final Path MARCH = Path.of("src/main/resources/assets/litelights/shaders/post/light_shafts.fsh");
    private static final int STEPS = 12;

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
    void everyPixelHasEachStepOnceInARound(int frames) {
        // a round can begin at any frame, as the history can be dropped at any
        for (long start : new long[] {0, 1, 7, 1_000_003}) {
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) {
                    int[] taken = new int[STEPS];
                    for (long frame = start; frame < start + frames; frame++) {
                        for (int step = SunbeamSpread.firstStep(x, y, frame, frames); step < STEPS; step += frames) {
                            taken[step]++;
                        }
                    }
                    int[] once = new int[STEPS];
                    Arrays.fill(once, 1);
                    assertEquals(Arrays.toString(once), Arrays.toString(taken), frames + " frames from " + start + " at " + x + ", " + y);
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
    void thePixelsAroundOneHaveAllStepsBetweenThem(int frames) {
        // light_shafts_smooth.fsh looks at 5 x 5 of them
        for (int turn = 0; turn < frames; turn++) {
            Set<Integer> seen = new HashSet<>();
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 5; x++) {
                    seen.add(SunbeamSpread.firstStep(x, y, turn, frames));
                }
            }
            assertEquals(frames, seen.size());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 5, 6, 7, 8, 9, 10})
    void thePatternJumpsInsteadOfDrifting(int frames) {
        Set<Integer> moves = new HashSet<>();
        for (int frame = 0; frame < frames; frame++) {
            moves.add(Math.floorMod(SunbeamSpread.turn(frame + 1, frames) - SunbeamSpread.turn(frame, frames), frames));
        }
        assertTrue(moves.size() > 1, "always moves by " + moves);
    }

    @Test
    void theShaderTakesAsManyFrames() throws IOException {
        assertTrue(Files.readString(MARCH).contains("const int MAX_SPREAD = " + SunbeamSpread.MOST_FRAMES + ";"));
    }

    @Test
    void enoughFramesAreJoinedForTwoRoundsAtLeast() {
        for (int frames = 1; frames <= SunbeamSpread.MOST_FRAMES; frames++) {
            assertTrue(SunbeamSpread.joinedMoving(frames) >= 2 * frames);
            assertTrue(SunbeamSpread.joinedStill(frames) >= SunbeamSpread.joinedMoving(frames));
        }
    }
}
