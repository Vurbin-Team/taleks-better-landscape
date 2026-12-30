package taleksbetterlandscape;

/**
 * Where a column sits on its mountain: how far below the local peak, and how far up from the local foot.
 * Pure Java, no Minecraft types, so it can be checked with plain javac (see PeakMathCheck).
 * All heights must come from the SAME height function, otherwise peak and own are biased against each other.
 */
public final class PeakMath {
    private static final int RINGS = 3;
    private static final int DIRECTIONS = 8;

    private PeakMath() {
    }

    public enum Mode {
        /** Blocks below the local peak. */
        DROP,
        /** 0 at the foot .. 1 at the ice line (peak minus ice_offset). */
        FRACTION,
        /** Steepness in blocks per block, measured over +-4 blocks. Always passes the relief gate. */
        SLOPE,
        /** Steepness of the real blocks in this chunk, see {@link #surfaceSlope}. No relief gate, no height estimates. */
        SURFACE;

        public static Mode parse(String s) {
            return switch (s) {
                case "drop" -> DROP;
                case "fraction" -> FRACTION;
                case "slope" -> SLOPE;
                case "surface_slope" -> SURFACE;
                default -> throw new IllegalArgumentException("peak mode must be 'drop', 'fraction', 'slope' or 'surface_slope', got '" + s + "'");
            };
        }

        public String id() {
            return switch (this) {
                case DROP -> "drop";
                case FRACTION -> "fraction";
                case SLOPE -> "slope";
                case SURFACE -> "surface_slope";
            };
        }
    }

    /** Highest and lowest height seen around a spot. */
    public record Relief(double peak, double foot) {
        public static Relief of(double[] heights) {
            double hi = Double.NEGATIVE_INFINITY;
            double lo = Double.POSITIVE_INFINITY;
            for (double h : heights) {
                hi = Math.max(hi, h);
                lo = Math.min(lo, h);
            }
            return new Relief(hi, lo);
        }

        /** Blocks below the peak. The column itself counts as a sample, so this is never negative. */
        public double drop(double own) {
            return Math.max(peak, own) - own;
        }

        /** 0 at the foot, 1 at the ice line, clamped. The column itself counts as a sample. */
        public double fraction(double own, double iceOffset) {
            double lo = Math.min(foot, own);
            double hi = Math.max(peak, own) - iceOffset;
            return hi <= lo ? 1 : Math.min(1, Math.max(0, (own - lo) / (hi - lo)));
        }

        /** Too low to be a mountain: snow, ice and the gradient are skipped. */
        public boolean tooLow(double own, double minRelief) {
            return Math.max(peak, own) - Math.min(foot, own) < minRelief;
        }
    }

    /**
     * The one decision the surface rule asks: does this column fall in [min, max] for the chosen mode?
     * Both ends are inclusive.
     */
    public static boolean matches(Relief r, double own, Mode mode, double min, double max,
                                  double iceOffset, double minRelief) {
        if (r.tooLow(own, minRelief)) {
            return false;
        }
        double v = mode == Mode.DROP ? r.drop(own) : r.fraction(own, iceOffset);
        return v >= min && v <= max;
    }

    /** Steepness from four heights taken 4 blocks west/east/north/south of the column: the steeper of the two axes. */
    public static double slope(double west, double east, double north, double south) {
        return Math.max(Math.abs(east - west), Math.abs(south - north)) / 8.0;
    }

    /**
     * Steepness of the actual terrain at a column of one chunk (local 0..15). An axis counts only when the ground
     * goes up on one side of the column and down on the other (neighbours 1 block away): then it is 1 or more
     * blocks per block. A tread 2 or more wide, a ledge beside a drop and a lone bump are all 0. The neighbour
     * chunk is not readable, so edge columns take the answer of the column next to them.
     */
    public static double surfaceSlope(java.util.function.IntBinaryOperator height, int x, int z) {
        int cx = Math.max(1, Math.min(14, x));
        int cz = Math.max(1, Math.min(14, z));
        return Math.max(through(height.applyAsInt(cx - 1, z), height.applyAsInt(cx, z), height.applyAsInt(cx + 1, z)),
            through(height.applyAsInt(x, cz - 1), height.applyAsInt(x, cz), height.applyAsInt(x, cz + 1)));
    }

    private static double through(int before, int own, int after) {
        return (long) (before - own) * (after - own) < 0 ? Math.abs(after - before) / 2.0 : 0;
    }

    public static boolean inRange(double v, double min, double max) {
        return v >= min && v <= max;
    }

    /**
     * Sample offsets {dx, dz} around a point: RINGS rings out to radius, DIRECTIONS points on each.
     * ponytail: one set of rings, so a peak that falls between two rings can be missed by a few blocks.
     */
    public static int[][] offsets(int radius) {
        int[][] out = new int[RINGS * DIRECTIONS][];
        int n = 0;
        for (int ring = 1; ring <= RINGS; ring++) {
            double r = radius * (double) ring / RINGS;
            for (int d = 0; d < DIRECTIONS; d++) {
                double a = 2 * Math.PI * d / DIRECTIONS;
                out[n++] = new int[] {(int) Math.round(r * Math.cos(a)), (int) Math.round(r * Math.sin(a))};
            }
        }
        return out;
    }
}
