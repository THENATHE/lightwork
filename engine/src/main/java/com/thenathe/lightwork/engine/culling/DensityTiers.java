/*
 * Adapted from Sodium Density Culling 1.0.1 by ol1v3, https://github.com/txnimc/SodiumDensityCulling:
 * the steps written as distance and count, and how they are read, are his, written anew here.
 * Its notice:
 *
 * Copyright (c) 2026 ol1v3
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.thenathe.lightwork.engine.culling;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The steps of density culling: from which distance on how many of a group are drawn. */
record DensityTiers(List<Tier> tiers, List<String> unreadable) {
    record Tier(double distance, int count) {
    }

    static final int NO_LIMIT = Integer.MAX_VALUE;

    /** Reads {@code 16:8, 32:4}. An entry that makes no sense is left out and listed in {@link #unreadable}. */
    static DensityTiers parse(String text) {
        List<Tier> tiers = new ArrayList<>();
        List<String> unreadable = new ArrayList<>();
        for (String entry : text.split(",")) {
            if (entry.isBlank()) {
                continue;
            }
            Tier tier = parseTier(entry);
            if (tier == null) {
                unreadable.add(entry.trim());
            } else {
                tiers.add(tier);
            }
        }
        tiers.sort(Comparator.comparingDouble(Tier::distance));
        return new DensityTiers(List.copyOf(tiers), List.copyOf(unreadable));
    }

    private static Tier parseTier(String entry) {
        String[] parts = entry.split(":", -1);
        if (parts.length != 2) {
            return null;
        }
        try {
            double distance = Double.parseDouble(parts[0].trim());
            int count = Integer.parseInt(parts[1].trim());
            return distance >= 0 && Double.isFinite(distance) && count >= 0 ? new Tier(distance, count) : null;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** How many are drawn at this distance, by the farthest step that is reached. */
    int limitAt(double distance) {
        int limit = NO_LIMIT;
        for (Tier tier : tiers) {
            if (distance >= tier.distance) {
                limit = tier.count;
            }
        }
        return limit;
    }
}
