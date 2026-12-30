package com.thenathe.layeredclouds;

import com.thenathe.layeredclouds.LayeredBodies.Random;

/**
 * The forms the bodies of the {@link FairClouds.Shapes#ONE_NINE} clouds take. A body's size says which kind it is, a clump,
 * a middling body or a tall cloud, and each kind has several forms, drawn from the body's own hash and kept for good. The
 * three great ones are a storm's shapes in fair weather: they are as dry and as bright as any other cloud.
 */
enum PuffForm {
    /** A small heap, two or three uneven heads. */
    SMALL_HEAP(Kind.CLUMP, 0.45, 1.0, 1.0, new Heaps(2, 3, 0.5, 0.62, 0.36, 0.56, 0.4, 0.9, 0.72, 0.0),
        new Build(1.3, 2.0, 0.4, 0.6, 0.12, 0.28, 0.4, 0.2), new Trim(1, 2, 0, 1, 0, 1), 1.2),
    /** A small cloud with one head standing well over the rest. */
    SMALL_TOWER(Kind.CLUMP, 0.25, 0.95, 1.7, new Heaps(2, 2, 0.5, 0.6, 0.4, 0.5, 0.3, 0.45, 0.8, 0.0),
        new Build(1.4, 1.9, 0.7, 0.9, 0.12, 0.24, 0.25, 0.3), new Trim(0, 1, 0, 1, 0, 0), 1.2),
    /** A long, thin scrap. */
    STREAK(Kind.CLUMP, 0.3, 0.9, 1.0, new Heaps(3, 4, 0.6, 0.8, 0.5, 0.75, 0.5, 0.9, 0.85, 0.35),
        new Build(2.6, 3.6, 0.4, 0.55, 0.12, 0.26, 0.4, 0.2), new Trim(0, 1, 0, 1, 0, 1), 1.2),

    /** A heap of a few uneven heads. */
    HEAP(Kind.MIDDLING, 0.3, 1.0, 1.0, new Heaps(3, 5, 0.5, 0.62, 0.36, 0.56, 0.35, 0.9, 0.72, 0.0),
        new Build(1.3, 2.2, 0.4, 0.62, 0.1, 0.24, 0.36, 0.3), new Trim(3, 5, 1, 2, 1, 2), 1.15),
    /** Two or three rounded heads standing apart on one low foot. */
    TWINS(Kind.MIDDLING, 0.27, 1.0, 1.35, new Heaps(2, 3, 0.52, 0.66, 0.42, 0.6, 0.75, 1.0, 1.2, 0.3),
        new Build(1.7, 2.5, 0.75, 1.0, 0.1, 0.2, 0.22, 0.25), new Trim(0, 2, 0, 1, 0, 1), 1.1),
    /** A row of turrets on a long, low shelf. */
    TURRETS(Kind.MIDDLING, 0.23, 1.05, 1.5, new Heaps(3, 5, 0.36, 0.48, 0.32, 0.42, 0.7, 1.0, 1.35, 0.24),
        new Build(2.2, 3.4, 0.9, 1.2, 0.1, 0.2, 0.15, 0.3), new Trim(0, 1, 1, 2, 0, 1), 1.1),
    /** A long, low, bent roll. */
    ROLL(Kind.MIDDLING, 0.2, 1.0, 0.85, new Heaps(4, 6, 0.6, 0.75, 0.55, 0.75, 0.55, 0.95, 0.9, 0.4),
        new Build(2.8, 4.2, 0.4, 0.6, 0.12, 0.28, 0.35, 0.2), new Trim(1, 3, 0, 1, 1, 2), 1.1),

    /** A broad heap of several heads. */
    TALL_HEAP(Kind.TALL, 0.5, 1.0, 1.0, new Heaps(4, 6, 0.5, 0.62, 0.36, 0.56, 0.35, 0.9, 0.72, 0.0),
        new Build(1.1, 1.8, 0.5, 0.78, 0.12, 0.24, 0.14, 0.4), new Trim(4, 7, 1, 3, 1, 3), 1.08),
    /** A towering heap: several heads climbing far over the others, one highest. */
    TOWERS(Kind.TALL, 0.22, 0.8, 1.0, new Heaps(4, 6, 0.56, 0.7, 0.4, 0.56, 0.4, 0.85, 0.72, 0.0),
        new Build(1.1, 1.7, 0.5, 0.75, 0.08, 0.16, 0.08, 0.35), new Trim(3, 5, 2, 3, 1, 3), 1.05),
    /** A great mass whose heads step down from one end to the other. */
    STEPPED(Kind.TALL, 0.16, 1.05, 1.0, new Heaps(4, 6, 0.6, 0.74, 0.42, 0.58, 0.8, 1.0, 0.8, 0.0),
        new Build(1.4, 2.2, 0.45, 0.65, 0.06, 0.12, 0.08, 0.35), new Trim(2, 4, 2, 4, 1, 3), 1.05),
    /** A tower grown until it spread into an anvil, as a mature thunderstorm's does. */
    DRY_ANVIL(Kind.TALL, 0.12, 0.8, 1.0, new Heaps(4, 6, 0.62, 0.76, 0.4, 0.54, 0.35, 0.65, 0.72, 0.0),
        new Build(1.0, 1.5, 0.5, 0.75, 0.06, 0.12, 0.06, 0.35), new Trim(2, 4, 1, 3, 1, 3), 1.0),

    /** A storm's mass, its heads as high as the storm lifts them. */
    STORM(Kind.STORM, 1.0, 1.0, 1.0, new Heaps(5, 7, 0.66, 0.8, 0.4, 0.56, 0.45, 0.95, 0.72, 0.0),
        new Build(1.0, 1.4, 0.45, 0.7, 0.04, 0.1, 0.05, 0.35), new Trim(2, 3, 2, 3, 2, 3), 1.0);

    /** A body's kind, by its rank among the bodies' sizes; a storm's own bodies are a kind apart. */
    enum Kind { CLUMP, MIDDLING, TALL, STORM }

    /** Two numbers to draw between. */
    record Range(double least, double most) {
        double draw(Random random) {
            return random.between(least, most);
        }

        /** A whole number, both ends as likely as those between. */
        int count(Random random) {
            return (int) random.between(least, most + 0.999);
        }
    }

    /**
     * The heaps along the cloud's line.
     *
     * @param count   how many there are
     * @param main    the tallest one's radius, as a share of the cloud's half-width
     * @param others  the other ones', the same
     * @param heights the other ones' height, as a share of the cloud's
     * @param apart   how far apart two in turn may stand, as a share of their radii added; from 1 on, only the foot joins them
     * @param foot    how high the low puffs that join them stand, as a share of the cloud's height; 0 for none
     */
    record Heaps(Range count, Range main, Range others, Range heights, double apart, double foot) {
        Heaps(double fewest, double most, double mainLeast, double mainMost, double othersLeast, double othersMost, double lowest, double highest,
              double apart, double foot) {
            this(new Range(fewest, most), new Range(mainLeast, mainMost), new Range(othersLeast, othersMost), new Range(lowest, highest), apart, foot);
        }
    }

    /**
     * How the cloud is built.
     *
     * @param stretch how much longer than wide the ground it covers is
     * @param plump   a puff's height over its middle, as a share of its radius
     * @param belly   how far a heap's first puff hangs under its middle, as a share of its radius
     * @param floors  how far apart the heaps' floors may lie, as a share of the cloud's height
     * @param lean    how far the heaps lean downwind, in blocks for each block of height
     */
    record Build(Range stretch, Range plump, Range belly, double floors, double lean) {
        Build(double shortest, double longest, double flattest, double plumpest, double shallowest, double deepest, double floors, double lean) {
            this(new Range(shortest, longest), new Range(flattest, plumpest), new Range(shallowest, deepest), floors, lean);
        }
    }

    /**
     * What is put on it and taken off.
     *
     * @param smallPuffs how many small puffs crowd each large one
     * @param shelves    how many shelves reach out
     * @param bites      how many bites are taken out
     */
    record Trim(Range smallPuffs, Range shelves, Range bites) {
        Trim(double fewestPuffs, double mostPuffs, double fewestShelves, double mostShelves, double fewestBites, double mostBites) {
            this(new Range(fewestPuffs, mostPuffs), new Range(fewestShelves, mostShelves), new Range(fewestBites, mostBites));
        }
    }

    final Kind kind;
    /** How many of its kind take it. */
    final double share;
    /** Its radius and height against its kind's. */
    final double size;
    final double tallness;
    final Heaps heaps;
    final Build build;
    final Trim trim;
    /** How much its radius is scaled for the cloud to cover the ground its radius says. */
    final double ground;

    PuffForm(Kind kind, double share, double size, double tallness, Heaps heaps, Build build, Trim trim, double ground) {
        this.kind = kind;
        this.share = share;
        this.size = size;
        this.tallness = tallness;
        this.heaps = heaps;
        this.build = build;
        this.trim = trim;
        this.ground = ground;
    }

    /** With less room over the floor than this, in steps, no cloud towers: there the great forms are plain tall heaps. */
    private static final int LEAST_ROOM = 48;

    /**
     * The form of a fair-weather body.
     *
     * @param highest how high a tall cloud may stand, in steps
     */
    static PuffForm of(Kind kind, long cellHash, int highest) {
        double drawn = LayeredNoise.unit(LayeredNoise.hash(cellHash, 0xF08));
        PuffForm last = STORM;
        for (PuffForm form : values()) {
            if (form.kind == kind) {
                last = form;
                drawn -= form.share;
                if (drawn < 0.0) {
                    break;
                }
            }
        }
        return last.great() && highest < LEAST_ROOM ? TALL_HEAP : last;
    }

    /** Whether it is one of a storm's shapes in fair weather. */
    boolean great() {
        return this == TOWERS || this == STEPPED || this == DRY_ANVIL;
    }

    /** How high a great form stands for its radius, and at the least, in blocks. */
    double heightFor(double radius, Random random) {
        Range ratio = switch (this) {
            case TOWERS -> new Range(1.0, 1.5);
            case STEPPED -> new Range(0.6, 0.85);
            default -> new Range(1.25, 1.65);
        };
        return Math.max(radius * ratio.draw(random), LEAST_GREAT_STEPS * LayeredLevels.STEP);
    }

    private static final double LEAST_GREAT_STEPS = 26.0;
}
