package com.thenathe.vibrancyvulkanized.air;

import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** Where the light of a lamp that stays where it is gets out into the air, and how far it gets. */
public final class LampAir {
    /** Models can stick out of their block by this much, and still be lit or in the way. */
    private static final int SLACK = 1;

    private final double x;
    private final double y;
    private final double z;
    /** The lamp's block and the six around it. */
    private final AirSpot block;
    private final AirSpot[] around = new AirSpot[SectionAir.SIDES];
    /** The block its light comes from, if that is another. */
    private final @Nullable AirSpot source;

    public LampAir(int blockX, int blockY, int blockZ, double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        block = new AirSpot(blockX, blockY, blockZ);
        around[0] = new AirSpot(blockX - 1, blockY, blockZ);
        around[1] = new AirSpot(blockX + 1, blockY, blockZ);
        around[2] = new AirSpot(blockX, blockY - 1, blockZ);
        around[3] = new AirSpot(blockX, blockY + 1, blockZ);
        around[4] = new AirSpot(blockX, blockY, blockZ - 1);
        around[5] = new AirSpot(blockX, blockY, blockZ + 1);

        int sourceX = Mth.floor(x);
        int sourceY = Mth.floor(y);
        int sourceZ = Mth.floor(z);
        boolean isInBlock = sourceX == blockX && sourceY == blockY && sourceZ == blockZ;
        source = isInBlock ? null : new AirSpot(sourceX, sourceY, sourceZ);
    }

    /** Whether any of its light could get to where the camera sees it. A lamp can be a full block, which its own light leaves on every side. */
    public boolean isConnected(AirMap map) {
        if (map.isReached(block) || source != null && map.isReached(source)) {
            return true;
        }

        if (block.look(map) && block.pocket != SectionAir.CLOSED) {
            return false;
        }

        for (AirSpot spot : around) {
            if (map.isReached(spot)) {
                return true;
            }
        }

        return false;
    }

    /** Follows the light as far as {@code radius}, which has to be less than 30. */
    public LampReach follow(AirMap map, double radius) {
        LampReach reach = new LampReach(map, x, y, z, radius + SLACK);
        reach.from(block);

        if (source != null) {
            reach.from(source);
        }

        if (block.look(map) && block.pocket == SectionAir.CLOSED) {
            for (AirSpot spot : around) {
                reach.from(spot);
            }
        }

        return reach;
    }
}
