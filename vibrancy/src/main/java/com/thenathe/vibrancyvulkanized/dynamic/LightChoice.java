package com.thenathe.vibrancyvulkanized.dynamic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Which of the moving lights cast shadows when there are many. */
final class LightChoice {
    /** Two lights this close to being the same, in levels, are one as far as shadows go. */
    private static final float SAME = 1.0F;
    /** How many blocks closer something counts that is this much brighter, and that already casts shadows. */
    private static final double BLOCKS_PER_LEVEL = 1.0;
    private static final double KEPT = 4.0;

    record Candidate(int id, Glow glow, double cameraDistance, boolean isChosen) {
        private double rank() {
            return cameraDistance - glow.luminance() * BLOCKS_PER_LEVEL - (isChosen ? KEPT : 0.0);
        }
    }

    private LightChoice() {
    }

    /**
     * The nearest and brightest, up to {@code most}. A light in the middle of a brighter one is left out, as it is nowhere
     * to be seen. The order stays the same as long as the lights do: brightest first.
     */
    static List<Candidate> choose(List<Candidate> candidates, int most) {
        List<Candidate> chosen = new ArrayList<>(candidates);
        chosen.sort(Comparator.comparingInt((Candidate candidate) -> -candidate.glow.luminance()).thenComparing(candidate -> !candidate.isChosen)
                .thenComparingInt(Candidate::id));
        List<Candidate> seen = new ArrayList<>();

        for (Candidate candidate : chosen) {
            if (seen.stream().noneMatch(brighter -> brighter.glow.outshines(candidate.glow, SAME))) {
                seen.add(candidate);
            }
        }

        if (seen.size() > most) {
            seen.sort(Comparator.comparingDouble(Candidate::rank));
            seen = new ArrayList<>(seen.subList(0, most));
        }

        seen.sort(Comparator.comparingInt((Candidate candidate) -> -candidate.glow.luminance()).thenComparingInt(Candidate::id));
        return seen;
    }
}
