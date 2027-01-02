package com.thenathe.lightwork.engine.world.block;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Which sides of a shape can carry a torch, a fence and so on. At the start the game asks this 18 times for each of its
 * 30,000 block states, and those have only a few hundred shapes between them.
 */
public final class SturdyFaces {
    private static final Counter ASKED = Counter.of("world.block_setup.sides_asked");
    private static final Counter WORKED_OUT = Counter.of("world.block_setup.shapes_worked_out");
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final SupportType[] TYPES = SupportType.values();
    /** One bit for each side and type. Shapes are only the same if they are the same object. */
    private static final Map<VoxelShape, Integer> SIDES = new ConcurrentHashMap<>();

    private SturdyFaces() {
    }

    /** {@code vanilla} answers for a block with this shape. */
    public static boolean carries(VoxelShape shape, SupportType type, Direction direction, BiPredicate<SupportType, Direction> vanilla) {
        ASKED.add();
        Integer sides = SIDES.get(shape);
        if (sides == null) {
            sides = workOut(vanilla);
            SIDES.put(shape, sides);
        }
        return (sides & bit(type, direction)) != 0;
    }

    private static int workOut(BiPredicate<SupportType, Direction> vanilla) {
        WORKED_OUT.add();
        int sides = 0;
        for (Direction direction : DIRECTIONS) {
            for (SupportType type : TYPES) {
                if (vanilla.test(type, direction)) {
                    sides |= bit(type, direction);
                }
            }
        }
        return sides;
    }

    private static int bit(SupportType type, Direction direction) {
        return 1 << direction.ordinal() * TYPES.length + type.ordinal();
    }

    /** All blocks are set up long before a world is there. */
    public static void forget() {
        SIDES.clear();
    }
}
