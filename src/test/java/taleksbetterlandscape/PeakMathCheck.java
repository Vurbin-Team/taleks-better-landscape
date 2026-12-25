package taleksbetterlandscape;

import taleksbetterlandscape.PeakMath.Mode;
import taleksbetterlandscape.PeakMath.Relief;

/**
 * One runnable check for PeakMath (pure Java, no Minecraft).
 * Run: javac -d /tmp/pm src/main/java/taleksbetterlandscape/PeakMath.java src/main/java/taleksbetterlandscape/HeightCache.java src/test/java/taleksbetterlandscape/PeakMathCheck.java
 *      java -cp /tmp/pm taleksbetterlandscape.PeakMathCheck
 */
public final class PeakMathCheck {
    static void check(boolean ok, String msg) {
        if (!ok) {
            throw new AssertionError(msg);
        }
    }

    static boolean drop(Relief r, double own, double min, double max) {
        return PeakMath.matches(r, own, Mode.DROP, min, max, 15, 32);
    }

    static boolean frac(Relief r, double own, double min, double max) {
        return PeakMath.matches(r, own, Mode.FRACTION, min, max, 15, 32);
    }

    public static void main(String[] args) {
        // sample points: 3 rings x 8 directions, never farther than the radius
        int[][] o = PeakMath.offsets(48);
        check(o.length == 24, "expected 24 offsets, got " + o.length);
        boolean east = false;
        for (int[] p : o) {
            check(Math.hypot(p[0], p[1]) <= 48.5, "offset too far: " + p[0] + "," + p[1]);
            east |= p[0] == 48 && p[1] == 0;
        }
        check(east, "outer ring must reach (48,0)");

        Relief r = Relief.of(new double[] {10, 90, 40});
        check(r.peak() == 90 && r.foot() == 10, "peak/foot from samples");

        // drop: blocks below the peak, never negative
        check(r.drop(80) == 10, "drop 80");
        check(r.drop(95) == 0, "own above peak gives 0");

        // snow zone = top 10 blocks, ice = next 5 (boundaries inclusive)
        Relief m = Relief.of(new double[] {10, 110}); // relief 100
        check(drop(m, 110, 0, 10), "summit is snow");
        check(drop(m, 100, 0, 10), "10 below summit still snow");
        check(!drop(m, 99, 0, 10), "11 below summit is not snow");
        check(drop(m, 99, 10, 15), "11 below summit is ice");
        check(drop(m, 95, 10, 15), "15 below summit is ice");
        check(!drop(m, 94, 10, 15), "16 below summit is not ice");

        // low hill: relief 20 < min_relief 32, nothing applies
        Relief hill = Relief.of(new double[] {70, 90});
        check(!drop(hill, 90, 0, 10), "low hill gets no snow");
        check(!frac(hill, 80, 0, 1), "low hill gets no gradient");
        // relief exactly 32 counts as a mountain
        check(drop(Relief.of(new double[] {58, 90}), 90, 0, 10), "relief 32 is enough");

        // gradient fraction: foot 10 .. ice line 110-15=95
        check(frac(m, 10, 0, 0), "foot is fraction 0");
        check(frac(m, 52.5, 0.5, 0.5), "middle is fraction 0.5");
        check(frac(m, 95, 1, 1), "ice line is fraction 1");
        check(frac(m, 105, 1, 1), "above ice line clamps to 1");
        check(frac(m, 5, 0, 0), "below foot clamps to 0");
        check(frac(m, 35, 0.25, 0.5), "35 is inside [0.25, 0.5]");
        check(!frac(m, 35, 0.5, 1), "35 is not inside [0.5, 1]");

        // own point outside the sampled cell still behaves (peak/foot widen to include it)
        check(Relief.of(new double[] {10, 110}).drop(120) == 0, "own above sampled peak");

        // mode names used in JSON
        check(Mode.parse("drop") == Mode.DROP && Mode.parse("fraction") == Mode.FRACTION, "mode names");
        try {
            Mode.parse("nope");
            throw new AssertionError("unknown mode must fail");
        } catch (IllegalArgumentException e) {
            check(e.getMessage().contains("nope"), "error names the bad value");
        }
        // slope: 8 blocks of rise over 8 blocks is 1.0; flat is 0; the steeper axis wins
        check(Math.abs(PeakMath.slope(60, 68, 64, 64) - 1.0) < 1e-9, "45 degree slope");
        check(PeakMath.slope(64, 64, 64, 64) == 0.0, "flat ground has no slope");
        check(Math.abs(PeakMath.slope(64, 66, 60, 68) - 1.0) < 1e-9, "steeper axis wins");
        check(PeakMath.Mode.parse("slope") == PeakMath.Mode.SLOPE && PeakMath.Mode.SLOPE.id().equals("slope"), "slope mode round trip");
        // height cache: one compute per 4x4 column, any block of the column hits it, a new world starts empty
        int[] calls = {0};
        Object w1 = new Object();
        check(HeightCache.get(w1, 100, -37, (x, z) -> { calls[0]++; return 91; }) == 91, "cache miss returns the computed height");
        check(HeightCache.get(w1, 103, -38, (x, z) -> { calls[0]++; return -1; }) == 91 && calls[0] == 1, "same 4x4 column is cached");
        check(HeightCache.get(w1, 104, -37, (x, z) -> { calls[0]++; return 7; }) == 7 && calls[0] == 2, "next column computes");
        check(HeightCache.get(w1, 0, 0, (x, z) -> Integer.MAX_VALUE) == Integer.MAX_VALUE
            && HeightCache.get(w1, 0, 0, (x, z) -> 1) == Integer.MAX_VALUE, "no-surface marker survives the cache");
        check(HeightCache.get(new Object(), 100, -37, (x, z) -> 55) == 55, "other world must not see old heights");
        // real surface: only 1 block per block or steeper counts, wherever the column sits in its chunk
        for (int x = 0; x < 16; x++) {
            double flat = PeakMath.surfaceSlope((a, b) -> 70, x, 8);
            double tread2 = PeakMath.surfaceSlope((a, b) -> 70 + a / 2, x, 8);
            double ledge = PeakMath.surfaceSlope((a, b) -> b < 9 ? 70 : 60, x, 8);
            double one = PeakMath.surfaceSlope((a, b) -> 70 + b, x, 8);
            double diagonal = PeakMath.surfaceSlope((a, b) -> 70 + a + b, x, 8);
            if (flat != 0 || tread2 != 0 || ledge != 0 || one != 1 || diagonal != 1) {
                throw new AssertionError("surfaceSlope " + x + ": " + flat + " " + tread2 + " " + ledge + " " + one + " " + diagonal);
            }
        }
        System.out.println("PeakMathCheck OK");
    }
}
