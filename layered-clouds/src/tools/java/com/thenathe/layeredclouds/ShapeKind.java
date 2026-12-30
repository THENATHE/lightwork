package com.thenathe.layeredclouds;

import java.util.EnumSet;
import java.util.Set;

/** The kinds of cloud the shape viewer sorts its samples into, in the order it lists them. */
enum ShapeKind {
    CLUMP(0, "Small heap", "The low level's smallest heaped clouds (the library calls them clumps)."),
    SMALL_TOWER(0, "Small tower", "A small cloud with one head standing over the rest.", PuffForm.SMALL_TOWER),
    STREAK(0, "Streak", "A small, long, thin cloud.", PuffForm.STREAK),
    MIDDLING(0, "Middling heap", "The low level's middling heaped clouds."),
    TWINS(0, "Twin heads", "A middling cloud of two or three rounded heads on one low foot.", PuffForm.TWINS),
    TURRETS(0, "Row of turrets", "A middling cloud: small towers in a row on a long, low shelf.", PuffForm.TURRETS),
    ROLL(0, "Long roll", "A middling cloud, long, low and bent.", PuffForm.ROLL),
    TALL(0, "Tall cloud", "The largest heaped clouds, reaching up through the levels."),
    TOWERS(0, "Fair-weather towers", "A towering cloud with several heads, in clear weather. Dry: no rain, no lightning.", PuffForm.TOWERS),
    STEPPED(0, "Fair-weather stepped mass", "A great cloud whose heads step down to one side, in clear weather. Dry.", PuffForm.STEPPED),
    DRY_ANVIL(0, "Fair-weather anvil", "A tower spread out into an anvil at its top, in clear weather. Dry.", PuffForm.DRY_ANVIL),
    JOINED(0, "Heaps grown together", "Two or more heaps close enough to touch: one cloud to the eye."),
    LOW_FLAT(0, "Low flat cloud", "The low level's flat clouds, with no heap in them."),
    MIDDLE_PATCH(1, "Middle level patch", "The second level's broad patches, 96 blocks over the low level."),
    HIGH_WISP(2, "High wisp", "The third level's small clouds in rows, 200 blocks over the low level."),
    TOP_SPECKLE(3, "Top speckle", "The fourth level's finest clouds, one step thick, 320 blocks over the low level."),
    LIFTED(0, "Heap lifted by a storm", "A middling or tall heap under a thunderstorm, which makes it grow. Shown without the storm's deck."),
    RAIN_MASS(0, "Rain mass", "A mass that stands over heavy rain. Shown without the deck and the neighbours it merges with in the sky."),
    STORM_MASS(0, "Storm mass", "A thunderstorm's mass with its towers, no anvil. Shown without the deck and its neighbours."),
    STORM_ANVIL(0, "Storm mass with anvil", "A mature thunderstorm's mass with its anvil. Shown without the deck and its neighbours."),
    RAIN_DECK(0, "Rain deck (a square of it)", "The layer that closes the sky in rain. It has no end, so this is a square cut out of it: its four "
        + "straight sides are the cut.");

    /** The low level's fair-weather clouds with a body in them, and the kinds a thunderstorm raises. */
    static final Set<ShapeKind> HEAPS = EnumSet.of(CLUMP, SMALL_TOWER, STREAK, MIDDLING, TWINS, TURRETS, ROLL, TALL, TOWERS, STEPPED, DRY_ANVIL,
        JOINED);
    static final Set<ShapeKind> UNDER_THUNDER = EnumSet.of(LIFTED, STORM_MASS, STORM_ANVIL);

    final int grid;
    final String label;
    final String about;
    /** The form it is, for the kinds only the puffed shapes have; otherwise null. */
    final PuffForm form;

    ShapeKind(int grid, String label, String about) {
        this(grid, label, about, null);
    }

    ShapeKind(int grid, String label, String about, PuffForm form) {
        this.grid = grid;
        this.label = label;
        this.about = about;
        this.form = form;
    }

    /** Whether a shape set draws clouds of this kind at all. */
    boolean in(FairClouds fair) {
        return form == null || fair.puffed();
    }

    /** The kind of a fair-weather body by its rank among the bodies' sizes and, with the puffed shapes, the form its hash gives it. */
    static ShapeKind ofBody(double rank, long cellHash, FairClouds fair) {
        PuffForm.Kind size = LayeredBodies.puffedKind(rank, fair);
        if (fair.puffed()) {
            PuffForm form = PuffForm.of(size, cellHash, LayeredLevels.topSteps(LayeredLevels.MOST_LEVELS));
            for (ShapeKind kind : values()) {
                if (kind.form == form) {
                    return kind;
                }
            }
        }
        return switch (size) {
            case CLUMP -> CLUMP;
            case MIDDLING -> MIDDLING;
            default -> TALL;
        };
    }

    /** The kind of the clouds on a level that hold no body. */
    static ShapeKind flatOn(int grid) {
        return switch (grid) {
            case 0 -> LOW_FLAT;
            case 1 -> MIDDLE_PATCH;
            case 2 -> HIGH_WISP;
            default -> TOP_SPECKLE;
        };
    }
}
