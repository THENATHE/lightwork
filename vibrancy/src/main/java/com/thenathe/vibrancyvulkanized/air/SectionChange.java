package com.thenathe.vibrancyvulkanized.air;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;

/**
 * What is different about a section since the mesh before, as far as lamps have to know.
 *
 * @param solid a bit for each eighth of the section, see {@link MeshPrint}, in which something solid or with holes changed
 * @param translucent the same for what colours light
 * @param opened whether light gets further than before, or not as far
 * @param isByPlayer whether it is from something the player did, who is looking at it
 */
public record SectionChange(int solid, int translucent, boolean opened, boolean isByPlayer) {
    private static final int ALL_CELLS = (1 << MeshPrint.CELLS) - 1;

    /** Only its light, or nothing at all. */
    public static final SectionChange NONE = new SectionChange(0, 0, false, false);
    /** For when it isn't known what was there. */
    public static final SectionChange EVERYTHING = new SectionChange(ALL_CELLS, ALL_CELLS, true, false);

    public boolean isNone() {
        return solid == 0 && translucent == 0 && !opened;
    }

    boolean changesShadows() {
        return solid != 0 || translucent != 0;
    }

    SectionChange and(SectionChange other) {
        return new SectionChange(solid | other.solid, translucent | other.translucent, opened || other.opened, isByPlayer || other.isByPlayer);
    }

    SectionChange byPlayer() {
        return new SectionChange(solid, translucent, opened, true);
    }

    /** Receives a box in the world. */
    @FunctionalInterface
    public interface BoxConsumer {
        void accept(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
    }

    /** Hands out where {@code cells} are, with everything that sticks out of the section. */
    public static void forEachBox(RenderSection section, int cells, BoxConsumer output) {
        for (int cell = 0; cell < MeshPrint.CELLS; cell++) {
            if ((cells & 1 << cell) != 0) {
                double x = section.getOriginX();
                double y = section.getOriginY();
                double z = section.getOriginZ();
                output.accept(
                        x + min(cell & 1), y + min(cell >> 1 & 1), z + min(cell >> 2),
                        x + max(cell & 1), y + max(cell >> 1 & 1), z + max(cell >> 2));
            }
        }
    }

    // models can reach one block out of their section, and up to there they count for the cell next to it
    private static int min(int half) {
        return half == 0 ? -1 : MeshPrint.CELL_SIZE;
    }

    private static int max(int half) {
        return half == 0 ? MeshPrint.CELL_SIZE : 2 * MeshPrint.CELL_SIZE + 1;
    }
}
