package com.thenathe.headroom.culling;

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
