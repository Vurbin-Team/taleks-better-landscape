// Terrain simulation of the stone-painting maths (old 4x4 heights vs HeightCache.smooth). Run: javac -d /tmp/s src/main/java/taleksbetterlandscape/{PeakMath,HeightCache}.java docs/tools/Sim.java && java -cp /tmp/s Sim
import taleksbetterlandscape.*;
import taleksbetterlandscape.PeakMath.*;
import java.util.function.*;

public class Sim {
    interface T { double h(double x, double z); }
    static double ss(double a, double b, double v) { double t = Math.max(0, Math.min(1, (v - a) / (b - a))); return t * t * (3 - 2 * t); }
    static double noise(double x, double z) { return Math.sin(x * 0.11 + Math.sin(z * 0.07) * 2) * Math.cos(z * 0.13 + x * 0.05) * 1.5; }

    static final int N = 400; // 400x400 blocks
    public static void main(String[] a) {
        Object[][] cases = {
            {"rolling meadow hills", (T) (x, z) -> 66 + 14 * Math.sin(x / 38.0) * Math.cos(z / 45.0) + 9 * Math.sin((x + z) / 21.0) + noise(x, z)},
            {"hills meeting the sea", (T) (x, z) -> 63 + (1 - ss(150, 260, x)) * (16 + 14 * Math.sin(z / 30.0) + 8 * Math.sin(x / 19.0)) - ss(230, 300, x) * 25 + noise(x, z)},
            {"U-valley with forest walls", (T) (x, z) -> 63 + 80 * ss(120, 200, Math.abs(x - 200)) + 4 * Math.sin(z / 40.0) + noise(x, z)},
            {"mountain massif", (T) (x, z) -> 70 + 170 * Math.pow(Math.max(0, 1 - Math.hypot(x - 200, z - 200) / 190.0), 1.4) + 6 * noise(x * 2, z * 2)},
        };
        for (Object[] c : cases) run((String) c[0], (T) c[1]);
    }

    static void run(String name, T t) {
        // 4x4 cells: value of a cell = floor(height at the cell's aligned corner) like estimateSurfaceHeight
        IntBinaryOperator cell = (x, z) -> (int) Math.floor(t.h(Math.floorDiv(x, 4) * 4 + 2, Math.floorDiv(z, 4) * 4 + 2));
        IntBinaryOperator raw = cell;
        DoubleBinaryOperator dummy = null;
        int[][] offs = PeakMath.offsets(48);
        double[][] oldS = new double[N][N], newS = new double[N][N], oldF = new double[N][N], newF = new double[N][N];
        double[][] oldD = new double[N][N], newD = new double[N][N];
        boolean[][] oldTooLow = new boolean[N][N], newTooLow = new boolean[N][N];
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            int cx = Math.floorDiv(x, 8) * 8 + 4, cz = Math.floorDiv(z, 8) * 8 + 4;
            double[] hs = new double[offs.length + 1];
            hs[0] = raw.applyAsInt(cx, cz);
            for (int i = 0; i < offs.length; i++) hs[i + 1] = raw.applyAsInt(cx + offs[i][0], cz + offs[i][1]);
            Relief r = Relief.of(hs);
            double ownO = raw.applyAsInt(x, z), ownN = HeightCache.smooth(cell, x, z);
            oldS[x][z] = PeakMath.slope(raw.applyAsInt(x - 4, z), raw.applyAsInt(x + 4, z), raw.applyAsInt(x, z - 4), raw.applyAsInt(x, z + 4));
            newS[x][z] = PeakMath.slope(HeightCache.smooth(cell, x - 4, z), HeightCache.smooth(cell, x + 4, z), HeightCache.smooth(cell, x, z - 4), HeightCache.smooth(cell, x, z + 4));
            oldF[x][z] = r.fraction(ownO, 0); newF[x][z] = r.fraction(ownN, 0);
            oldD[x][z] = r.drop(ownO); newD[x][z] = r.drop(ownN);
            oldTooLow[x][z] = r.tooLow(ownO, 22); newTooLow[x][z] = r.tooLow(ownN, 22);
        }
        System.out.println("== " + name);
        {
            double oe = 0, ne = 0; int all = 0;
            for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) {
                all++;
                if (!oldTooLow[x][z]) { double v = oldS[x][z]; oe += v >= 0.5 ? 1 : v >= 0.28 ? 0.5 : 0; }
                if (!newTooLow[x][z]) { double v = newS[x][z]; ne += v >= 0.47 ? 1 : v >= 0.42 ? .85 : v >= 0.38 ? .70 : v >= 0.35 ? .5 : v >= 0.31 ? .3 : v >= 0.27 ? .15 : 0; }
            }
            System.out.printf("   expected stone share, first approved version %.1f%%  vs now %.1f%%%n", 100 * oe / all, 100 * ne / all);
        }
        {
            double[] olds = {0.60, 0.52, 0.44, 0.36, 0.28, 0.20};
            java.util.List<Double> nv = new java.util.ArrayList<>();
            int ov[] = new int[olds.length];
            for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) {
                if (!oldTooLow[x][z]) for (int i = 0; i < olds.length; i++) if (oldS[x][z] >= olds[i]) ov[i]++;
                if (!newTooLow[x][z]) nv.add(newS[x][z]);
            }
            java.util.Collections.sort(nv, java.util.Collections.reverseOrder());
            StringBuilder sb = new StringBuilder("   matching coverage, old->new threshold:");
            for (int i = 0; i < olds.length; i++) { int k = Math.min(nv.size() - 1, Math.max(0, ov[i] - 1)); sb.append(String.format("  %.2f->%.2f", olds[i], ov[i] == 0 ? 0.0 : nv.get(k))); }
            System.out.println(sb);
        }
        // painted share (slope >= 0.28 and relief gate), old vs new
        double[] th = {0.20, 0.36, 0.60};
        for (double s : th) {
            int o = 0, n = 0, eligible = 0;
            for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) {
                if (!oldTooLow[x][z]) { eligible++; if (oldS[x][z] >= s) o++; }
                if (!newTooLow[x][z] && newS[x][z] >= s) n++;
            }
            System.out.printf("   slope>=%.2f: old %.1f%%  new %.1f%%  (of all columns)%n", s, 100.0 * o / ((N - 16) * (N - 16)), 100.0 * n / ((N - 16) * (N - 16)));
        }
        // grid artefact: edges of the (slope>=0.36) mask that sit on a 4-block line vs elsewhere
        int[] g = edges(oldS, 0.36), h = edges(newS, 0.36);
        System.out.printf("   slope>=0.36 mask edges on a 4-grid line: old %.0f%% (%d edges)  new %.0f%% (%d edges)%n", 100.0 * g[0] / Math.max(1, g[1]), g[1], 100.0 * h[0] / Math.max(1, h[1]), h[1]);
        // gradient bands (fraction 0.12/0.30/0.55/0.80), mountains' drop bands
        double[] fb = {0.12, 0.30, 0.55, 0.80};
        int changed = 0, tot = 0; double maxdf = 0;
        for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) {
            if (oldTooLow[x][z]) continue; tot++;
            if (band(fb, oldF[x][z]) != band(fb, newF[x][z])) changed++;
            maxdf = Math.max(maxdf, Math.abs(oldF[x][z] - newF[x][z]));
        }
        int[] fe = edges(oldF, 0.30), fn = edges(newF, 0.30);
        System.out.printf("   fraction bands: %.1f%% of columns change band, max |dfraction| %.3f; edge of the 0.30 line on a 4-grid line: old %.0f%% new %.0f%%%n", 100.0 * changed / Math.max(1, tot), maxdf, 100.0 * fe[0] / Math.max(1, fe[1]), 100.0 * fn[0] / Math.max(1, fn[1]));
        double md = 0; for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) md = Math.max(md, Math.abs(oldD[x][z] - newD[x][z]));
        System.out.printf("   drop (mountain snow/rock lines) max shift: %.2f blocks; tooLow flips: %d%n", md, flips(oldTooLow, newTooLow));
    }
    static int band(double[] b, double v) { int i = 0; while (i < b.length && v >= b[i]) i++; return i; }
    static int flips(boolean[][] a, boolean[][] b) { int c = 0; for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) if (a[x][z] != b[x][z]) c++; return c; }
    // returns {edges on x%4==0 lines, all edges} along x for a >= threshold mask
    static int[] edges(double[][] v, double th) {
        int on = 0, all = 0;
        for (int x = 9; x < N - 9; x++) for (int z = 8; z < N - 8; z++) {
            boolean p = v[x - 1][z] >= th, q = v[x][z] >= th;
            if (p != q) { all++; if (x % 4 == 0) on++; }
        }
        return new int[] {on, all};
    }
}
