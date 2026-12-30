package com.thenathe.layeredclouds;

/**
 * One puff of a cloud: a flattened ball of rising air, its rim roughened by noise. In every column it is a single run of
 * steps, worked out directly from how far out the column is, so a cloud of many puffs is quick to fill and gets its
 * overhangs and the open air between its parts for nothing.
 *
 * <p>The upper and the lower half have rims of their own. If they shared one, every edge would be an upright wall.
 *
 * @param x       its middle in cloud space, in blocks
 * @param y       the height of its middle over the floor, in blocks
 * @param radius  how far it reaches across, in blocks
 * @param up      how far its top stands over its middle, in blocks
 * @param down    how far its belly hangs under its middle, in blocks
 * @param rough   how far the noise moves its rim in and out, as a share of its radius
 * @param stretch how much longer than wide it is along its heading, 1 for round
 * @param cos     its heading
 * @param seed    its own, so its rim is its own
 */
record Puff(double x, double z, double y, double radius, double up, double down, double rough, double stretch, double cos, double sin,
            long seed) {
    /** The rim's noise is this long, as a share of the radius, and at least this many boxes, so no bend is a single box. */
    private static final double RIM_LENGTH = 0.55;
    private static final double LEAST_RIM_CELLS = 3.4;

    static Puff round(double x, double z, double y, double radius, double up, double down, double rough, long seed) {
        return new Puff(x, z, y, radius, up, down, rough, 1.0, 1.0, 0.0, seed);
    }

    /** The furthest any part of it lies from its middle across, in blocks. */
    double reach() {
        return radius * Math.sqrt(stretch) * (1.0 + rough);
    }

    /** A puff on a grid of boxes this wide, ready to be asked column by column. */
    Reader reader(int cell) {
        return new Reader(this, cell);
    }

    /** Reads a puff's top and underside a column at a time; one for each thread. */
    static final class Reader {
        private final Puff puff;
        private final double perLong;
        private final double perWide;
        private final double noisePerBlock;
        private final double upperX;
        private final double upperZ;
        private final double lowerX;
        private final double lowerZ;
        /** The column's top and underside, in blocks over the floor, after {@link #reads} said it holds cloud. */
        double top;
        double bottom;

        private Reader(Puff puff, int cell) {
            this.puff = puff;
            double root = Math.sqrt(puff.stretch);
            perLong = 1.0 / (puff.radius * root);
            perWide = root / puff.radius;
            noisePerBlock = 1.0 / Math.max(cell * LEAST_RIM_CELLS, puff.radius * RIM_LENGTH);
            upperX = PuffNoise.startX(puff.seed);
            upperZ = PuffNoise.startZ(puff.seed);
            lowerX = PuffNoise.startX(puff.seed >>> 32);
            lowerZ = PuffNoise.startZ(puff.seed >>> 32);
        }

        /** Whether the puff holds cloud in the column at a point, whose run is then in {@link #top} and {@link #bottom}. */
        boolean reads(double pointX, double pointZ) {
            double dx = pointX - puff.x;
            double dz = pointZ - puff.z;
            double along = (dx * puff.cos + dz * puff.sin) * perLong;
            double across = (dz * puff.cos - dx * puff.sin) * perWide;
            double distance = along * along + across * across;
            double most = 1.0 + puff.rough;
            if (distance >= most * most) {
                return false;
            }
            double noiseX = dx * noisePerBlock;
            double noiseZ = dz * noisePerBlock;
            double upperRim = 1.0 + puff.rough * PuffNoise.at(noiseX + upperX, noiseZ + upperZ);
            double lowerRim = 1.0 + puff.rough * PuffNoise.at(noiseX + lowerX, noiseZ + lowerZ);
            double upper = 1.0 - distance / (upperRim * upperRim);
            double lower = 1.0 - distance / (lowerRim * lowerRim);
            if (upper <= 0.0 && lower <= 0.0) {
                return false;
            }
            top = puff.y + (upper > 0.0 ? puff.up * CROWN.at(upper) : 0.0);
            bottom = puff.y - (lower > 0.0 ? puff.down * BELLY.at(lower) : 0.0);
            return true;
        }
    }

    /**
     * How a puff's top falls from its middle to its rim: a ball's own curve is upright at the rim, so this is a little
     * more slanted, and the flank climbs in stairs.
     */
    private static final Curve CROWN = new Curve(0.62);
    /** How its belly rises to the rim: fairly level over the middle, then quickly up. */
    private static final Curve BELLY = new Curve(0.42);

    /** The powers of 0 to 1, looked up. {@link StrictMath}, so every machine fills the same boxes. */
    private static final class Curve {
        private static final int STEPS = 256;
        private final double[] values = new double[STEPS + 2];

        Curve(double power) {
            for (int step = 0; step <= STEPS; step++) {
                values[step] = StrictMath.pow(step / (double) STEPS, power);
            }
            values[STEPS + 1] = 1.0;
        }

        double at(double share) {
            double place = share * STEPS;
            int below = (int) place;
            return values[below] + (values[below + 1] - values[below]) * (place - below);
        }
    }
}
