package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The weather the Layered clouds group themselves around, at one tick: the deck over the whole sky
 * (vanilla's rain) and where the storms are. Whoever draws the clouds hands it in: LiteLights from
 * its own sky (LiteLights' weather, or Almanac's storms through it), Almanac from its storms when it
 * draws the clouds itself; so both put their storms in the same places.
 *
 * <p>Everything here is in cloud space (the space that rides the wind), the same as the cells:
 * a storm's centre at the tick, less the wind's drift by then.
 */
public final class LayeredWeather {
    /**
     * Where the wind blows the clouds when no one says, in radians from +x toward +z: west, the way vanilla's clouds
     * drift.
     */
    static final double DEFAULT_DOWNWIND = Math.PI;

    /** A clear sky: no deck, no storm anywhere. */
    public static final LayeredWeather CLEAR = new LayeredWeather(0.0f, 0.0f, new Area[0], DEFAULT_DOWNWIND);

    /** How far a storm's edge noise pushes its outline in and out, as a share of the distance from its middle. */
    private static final double EDGE_NOISE = 0.14;
    private static final int EDGE_OCTAVES = 2;
    /** How many parts along each side a rectangle is looked at in where one look leaves open what the weather is there. */
    private static final int SPAN_PARTS = 5;
    /** What is allowed for rounding where a storm is asked for the least and the most it has over a rectangle. */
    private static final double SLACK = 1.0e-5;

    private final float overcast;
    private final float overcastStrength;
    private final Area[] areas;
    private final double downwind;

    private LayeredWeather(float overcast, float overcastStrength, Area[] areas, double downwind) {
        this.overcast = overcast;
        this.overcastStrength = overcastStrength;
        this.areas = areas;
        this.downwind = downwind;
    }

    /**
     * One storm's area at the tick, in cloud space: an ellipse (or, given lobes, the union of a few
     * ellipses shaped like it), solid inside {@code inner} of its size and fading out to {@code outer}.
     *
     * @param id       the storm's own number, for its ragged edge's noise
     * @param centreX  its middle in cloud space, x
     * @param centreZ  the same, z
     * @param angle    the direction of its long axis, in radians from +x toward +z
     * @param longAxis its long semi-axis, in blocks, at its size now
     * @param shortAxis its short semi-axis
     * @param inner    out to this part of its size the deck is whole (a weather mod's rain core)
     * @param outer    the deck fades out by this part of its size
     * @param amount   how much of it there is, 0..1
     * @param strength how dark and stormy, 0..1
     * @param thunder  whether it is a thunderstorm (tall dark bodies all the way up)
     * @param lobes    its outline as lobes in its own frame, where the ellipse is the unit circle; empty for the ellipse
     * @since 1.0.0
     */
    public record StormArea(long id, double centreX, double centreZ, double angle, double longAxis, double shortAxis,
                            double inner, double outer, float amount, float strength, boolean thunder, List<Lobe> lobes) {
        public StormArea {
            lobes = List.copyOf(lobes);
        }
    }

    /**
     * One lobe of a storm's outline: its centre {@code along} long semi-axes and {@code across}
     * short ones from the storm's middle, an ellipse shaped like the storm's, {@code radius} times it.
     *
     * @since 1.0.0
     */
    public record Lobe(double along, double across, double radius) {
    }

    /**
     * The weather of one tick.
     *
     * @param overcast         the deck over the whole sky, 0..1 (vanilla's rain closing in)
     * @param overcastStrength how dark that deck is, 0..1
     * @param storms           the storms' areas, in cloud space
     * @since 1.0.0
     */
    public static LayeredWeather of(float overcast, float overcastStrength, List<StormArea> storms) {
        List<Area> areas = new ArrayList<>(storms.size());
        for (StormArea storm : storms) {
            if (storm.amount() > 0.0f && storm.longAxis() > 0.0 && storm.shortAxis() > 0.0) {
                areas.add(Area.of(storm));
            }
        }
        return new LayeredWeather(overcast, overcastStrength, areas.toArray(Area[]::new), DEFAULT_DOWNWIND);
    }

    /**
     * The same weather with the wind blowing toward a direction in cloud space: the way the clouds drift. A mature
     * storm's anvil spreads and its towers lean that way. Without it the wind blows west, as vanilla's clouds drift; a
     * still wind (both 0) keeps the direction it had.
     *
     * @param towardX the wind's x, in any unit (a velocity will do)
     * @param towardZ the wind's z, in the same unit
     * @since 1.5.0
     */
    public LayeredWeather withWind(double towardX, double towardZ) {
        if (!Double.isFinite(towardX) || !Double.isFinite(towardZ) || towardX == 0.0 && towardZ == 0.0) {
            return this;
        }
        return new LayeredWeather(overcast, overcastStrength, areas, Math.atan2(towardZ, towardX));
    }

    /** Where the wind blows the clouds, in radians from +x toward +z. */
    double downwind() {
        return downwind;
    }

    /** The deck over the whole sky (vanilla's rain), 0..1. */
    public float overcast() {
        return overcast;
    }

    /** Whether any storm's area reaches into a rectangle of cloud space. */
    public boolean touches(double minX, double minZ, double maxX, double maxZ) {
        for (Area area : areas) {
            if (area.reaches(minX, minZ, maxX, maxZ)) {
                return true;
            }
        }
        return false;
    }

    /** The storms that reach into a rectangle, to sample many cells inside it without looking at the rest. */
    public LayeredWeather within(double minX, double minZ, double maxX, double maxZ) {
        int reaching = 0;
        for (Area area : areas) {
            reaching += area.reaches(minX, minZ, maxX, maxZ) ? 1 : 0;
        }
        if (reaching == areas.length) {
            return this;
        }
        Area[] near = new Area[reaching];
        int at = 0;
        for (Area area : areas) {
            if (area.reaches(minX, minZ, maxX, maxZ)) {
                near[at++] = area;
            }
        }
        return new LayeredWeather(overcast, overcastStrength, near, downwind);
    }

    /** Whether the sky as a whole, away from every storm, has the same weather under both. */
    boolean sameOvercast(LayeredWeather other) {
        return overcast == other.overcast && overcastStrength == other.overcastStrength;
    }

    /** Whether the storms that reach into a rectangle are the very same under both, and the overcast too. */
    boolean sameStormsOver(LayeredWeather other, double minX, double minZ, double maxX, double maxZ) {
        return this == other || sameOvercast(other)
            && Arrays.equals(within(minX, minZ, maxX, maxZ).areas, other.within(minX, minZ, maxX, maxZ).areas);
    }

    /**
     * Between what the deck and the storminess ({@link Sample}) surely lie anywhere in a rectangle of cloud space. Storms
     * creep along all the time, but most of what lies under one is as dark as its heart or as the overcast round it,
     * wherever it has got to: there the two ends meet.
     */
    Span over(double minX, double minZ, double maxX, double maxZ) {
        LayeredWeather near = within(minX, minZ, maxX, maxZ);
        Span span = new Span();
        near.widen(span, minX, minZ, maxX, maxZ);
        if (span.evenDeck() && span.evenStorm()) {
            return span;
        }
        // The smaller a place the surer: part by part, and all of it between the least and the most of any.
        span = new Span();
        double partX = (maxX - minX) / SPAN_PARTS;
        double partZ = (maxZ - minZ) / SPAN_PARTS;
        for (int part = 0; part < SPAN_PARTS * SPAN_PARTS; part++) {
            double fromX = minX + part % SPAN_PARTS * partX;
            double fromZ = minZ + part / SPAN_PARTS * partZ;
            near.widen(span, fromX, fromZ, fromX + partX, fromZ + partZ);
        }
        return span;
    }

    /** Widens a span to what a rectangle may have, taken as a whole. */
    private void widen(Span span, double minX, double minZ, double maxX, double maxZ) {
        float leastDeck = overcast;
        float mostDeck = overcast;
        float leastStorm = overcast * overcastStrength;
        float mostStorm = leastStorm;
        for (Area area : areas) {
            if (area.reaches(minX, minZ, maxX, maxZ)) {
                float least = area.leastOver(minX, minZ, maxX, maxZ);
                float most = area.mostOver(minX, minZ, maxX, maxZ);
                leastDeck = Math.max(leastDeck, least);
                mostDeck = Math.max(mostDeck, most);
                leastStorm = Math.max(leastStorm, least * area.strength);
                mostStorm = Math.max(mostStorm, most * area.strength);
            }
        }
        span.leastDeck = Math.min(span.leastDeck, leastDeck);
        span.mostDeck = Math.max(span.mostDeck, mostDeck);
        span.leastStorm = Math.min(span.leastStorm, Math.min(1.0f, leastStorm));
        span.mostStorm = Math.max(span.mostStorm, Math.min(1.0f, mostStorm));
    }

    static final class Span {
        float leastDeck = Float.POSITIVE_INFINITY;
        float mostDeck = Float.NEGATIVE_INFINITY;
        float leastStorm = Float.POSITIVE_INFINITY;
        float mostStorm = Float.NEGATIVE_INFINITY;

        boolean evenDeck() {
            return leastDeck == mostDeck;
        }

        boolean evenStorm() {
            return leastStorm == mostStorm;
        }
    }

    /** The weather at a point of cloud space. */
    public void sample(double cloudX, double cloudZ, Sample into) {
        float deck = overcast;
        float storm = overcast * overcastStrength;
        float localDeck = 0.0f;
        float thunder = 0.0f;
        for (Area area : areas) {
            float value = area.value(cloudX, cloudZ);
            if (value <= 0.0f) {
                continue;
            }
            storm = Math.max(storm, value * area.strength);
            if (area.thunder) {
                thunder = Math.max(thunder, value);
            } else {
                localDeck = Math.max(localDeck, value);
            }
        }
        deck = Math.max(deck, localDeck);
        // A thunderstorm stands over a deck of its own.
        deck = Math.max(deck, thunder);
        into.deck = deck;
        into.storm = Math.min(1.0f, storm);
        into.thunder = thunder;
        // Clouds build up where a storm is, not under the plain overcast of a rainy day: the rain
        // cores (a weather mod's storms, or LiteLights' own cores in vanilla rain) lift them part
        // way, a thunderstorm all the way.
        into.lift = Math.max(0.5f * localDeck, thunder);
    }

    /** The weather at a point: how much deck, how dark, how much thunder, and how far it lifts the clouds there. */
    public static final class Sample {
        public float deck;
        public float storm;
        public float thunder;
        public float lift;
    }

    /** One storm's area at the tick, in cloud space. */
    private record Area(double centreX, double centreZ, double cos, double sin, double longAxis, double shortAxis, double inner,
                        double outer, float amount, float strength, boolean thunder, long seed, double[] lobes, double extent) {
        static Area of(StormArea storm) {
            double[] lobes = new double[storm.lobes().size() * 3];
            double extent = 1.0;
            for (int i = 0; i < storm.lobes().size(); i++) {
                Lobe lobe = storm.lobes().get(i);
                lobes[i * 3] = lobe.along();
                lobes[i * 3 + 1] = lobe.across();
                lobes[i * 3 + 2] = lobe.radius();
                extent = Math.max(extent, Math.hypot(lobe.along(), lobe.across()) + lobe.radius() * storm.outer());
            }
            return new Area(storm.centreX(), storm.centreZ(), StrictMath.cos(storm.angle()), StrictMath.sin(storm.angle()),
                storm.longAxis(), storm.shortAxis(), storm.inner(), storm.outer(), storm.amount(), storm.strength(),
                storm.thunder(), LayeredNoise.hash(storm.id(), 0x1A7E5L), lobes, lobes.length == 0 ? 1.0 : extent / storm.outer());
        }

        boolean reaches(double minX, double minZ, double maxX, double maxZ) {
            double reach = longAxis * outer * extent / (1.0 - EDGE_NOISE);
            double dx = Math.max(0.0, Math.max(minX - centreX, centreX - maxX));
            double dz = Math.max(0.0, Math.max(minZ - centreZ, centreZ - maxZ));
            return dx * dx + dz * dz < reach * reach;
        }

        /** At most what {@link #value} gives anywhere in a rectangle: all of the amount where it lies wholly in the storm's heart. */
        float leastOver(double minX, double minZ, double maxX, double maxZ) {
            double furthest = edgedFrom(minX, minZ, maxX, maxZ, 1.0);
            if (furthest >= outer) {
                return 0.0f;
            }
            return furthest <= inner ? amount : Math.max(0.0f, fading(furthest) - (float) SLACK);
        }

        /** At least what {@link #value} gives anywhere in a rectangle. */
        float mostOver(double minX, double minZ, double maxX, double maxZ) {
            double nearest = edgedFrom(minX, minZ, maxX, maxZ, -1.0);
            if (nearest >= outer) {
                return 0.0f;
            }
            return nearest <= inner ? amount : Math.min(amount, fading(nearest) + (float) SLACK);
        }

        /**
         * How far from the storm's middle a rectangle reaches, its ragged edge counted in, or how near: from what there is at
         * the rectangle's middle and the most that it can change by on the way to a corner.
         *
         * @param way 1 for how far, -1 for how near
         */
        private double edgedFrom(double minX, double minZ, double maxX, double maxZ, double way) {
            double dx = (minX + maxX) * 0.5 - centreX;
            double dz = (minZ + maxZ) * 0.5 - centreZ;
            double along = dx * cos + dz * sin;
            double across = dz * cos - dx * sin;
            double toCorner = Math.hypot(maxX - minX, maxZ - minZ) * 0.5;
            double narrowest = 1.0;
            for (int lobe = 0; lobe < lobes.length; lobe += 3) {
                narrowest = Math.min(narrowest, lobes[lobe + 2]);
            }
            double distance = distanceAt(along / longAxis, across / shortAxis) + way * toCorner / (Math.min(longAxis, shortAxis) * narrowest);
            double noise = ragged(along, across) + way * 2.0 * LayeredNoise.steepest(EDGE_OCTAVES) * toCorner / raggedSize();
            return Math.max(0.0, distance) * (1.0 + EDGE_NOISE * Math.clamp(noise, -1.0, 1.0)) + way * SLACK;
        }

        /** How far a point is from the storm's middle in its own frame, where its outline lies at 1. */
        private double distanceAt(double a, double b) {
            if (lobes.length == 0) {
                return Math.sqrt(a * a + b * b);
            }
            // The nearest lobe's own distance: inside the outline where it is under 1.
            double distance = Double.MAX_VALUE;
            for (int i = 0; i < lobes.length; i += 3) {
                double u = a - lobes[i];
                double v = b - lobes[i + 1];
                distance = Math.min(distance, Math.sqrt(u * u + v * v) / lobes[i + 2]);
            }
            return distance;
        }

        /** How far the outline wanders out or in, 1 to -1, in lobes that travel with the storm. */
        private double ragged(double along, double across) {
            return LayeredNoise.fractal(seed, along / raggedSize(), across / raggedSize(), EDGE_OCTAVES) * 2.0 - 1.0;
        }

        private double raggedSize() {
            return shortAxis * 0.35;
        }

        /** What is left of the storm between its heart and its edge. */
        private float fading(double distance) {
            double t = (distance - inner) / (outer - inner);
            return (float) (amount * (1.0 - t * t * (3.0 - 2.0 * t)));
        }

        float value(double x, double z) {
            double dx = x - centreX;
            double dz = z - centreZ;
            double along = dx * cos + dz * sin;
            double across = dz * cos - dx * sin;
            double distance = distanceAt(along / longAxis, across / shortAxis);
            if (distance >= outer / (1.0 - EDGE_NOISE)) {
                return 0.0f;
            }
            double edged = distance * (1.0 + EDGE_NOISE * ragged(along, across));
            if (edged >= outer) {
                return 0.0f;
            }
            if (edged <= inner) {
                return amount;
            }
            return fading(edged);
        }

        /** By the lobes' own numbers, which a record would only compare as one list with another. */
        @Override
        public boolean equals(Object other) {
            return other instanceof Area area && centreX == area.centreX && centreZ == area.centreZ && cos == area.cos && sin == area.sin
                && longAxis == area.longAxis && shortAxis == area.shortAxis && inner == area.inner && outer == area.outer
                && amount == area.amount && strength == area.strength && thunder == area.thunder && seed == area.seed
                && extent == area.extent && Arrays.equals(lobes, area.lobes);
        }

        @Override
        public int hashCode() {
            return Long.hashCode(seed) * 31 + Double.hashCode(centreX) * 17 + Double.hashCode(centreZ);
        }
    }
}
