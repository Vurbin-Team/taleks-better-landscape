// Relief-cell alignment: per-cell vs blended peak/foot. Run like Sim.java.
import taleksbetterlandscape.*;
import taleksbetterlandscape.PeakMath.*;
import java.util.function.*;

public class Sim3 {
    static final int N = 400, CELL = 8;
    static double h(double x, double z) { // gentle forest hills, relief around the 22-block gate
        return 66 + 9 * Math.sin(x / 41.0) * Math.cos(z / 37.0) + 5 * Math.sin((x - z) / 23.0) + 2 * Math.sin(x / 9.0 + z / 13.0);
    }
    public static void main(String[] a) {
        IntBinaryOperator cell = (x, z) -> (int) Math.floor(h(Math.floorDiv(x, 4) * 4 + 2, Math.floorDiv(z, 4) * 4 + 2));
        int[][] offs = PeakMath.offsets(48);
        java.util.Map<Long, Relief> cache = new java.util.HashMap<>();
        java.util.function.BiFunction<Integer, Integer, Relief> cellRelief = (i, j) -> cache.computeIfAbsent(((long) i << 32) ^ (j & 0xFFFFFFFFL), k -> {
            int cx = i * CELL + CELL / 2, cz = j * CELL + CELL / 2;
            double[] hs = new double[offs.length + 1];
            hs[0] = cell.applyAsInt(cx, cz);
            for (int n = 0; n < offs.length; n++) hs[n + 1] = cell.applyAsInt(cx + offs[n][0], cz + offs[n][1]);
            return Relief.of(hs);
        });
        for (int mode = 0; mode < 2; mode++) { // 0 = per-cell relief (current), 1 = blended between the 4 nearest cell centres
            boolean[][] low = new boolean[N][N]; double[][] fr = new double[N][N];
            for (int x = 8; x < N - 8; x++) for (int z = 8; z < N - 8; z++) {
                double own = HeightCache.smooth(cell, x, z);
                Relief r;
                if (mode == 0) r = cellRelief.apply(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
                else {
                    int i = Math.floorDiv(x - 4, CELL), j = Math.floorDiv(z - 4, CELL);
                    double fx = (x - 4 - i * CELL) / (double) CELL, fz = (z - 4 - j * CELL) / (double) CELL;
                    Relief r00 = cellRelief.apply(i, j), r10 = cellRelief.apply(i + 1, j), r01 = cellRelief.apply(i, j + 1), r11 = cellRelief.apply(i + 1, j + 1);
                    double pk = (r00.peak() * (1 - fx) + r10.peak() * fx) * (1 - fz) + (r01.peak() * (1 - fx) + r11.peak() * fx) * fz;
                    double ft = (r00.foot() * (1 - fx) + r10.foot() * fx) * (1 - fz) + (r01.foot() * (1 - fx) + r11.foot() * fx) * fz;
                    r = new Relief(pk, ft);
                }
                low[x][z] = r.tooLow(own, 22); fr[x][z] = r.fraction(own, 0);
            }
            int g8 = 0, all = 0, f8 = 0, fall = 0, paintedLow = 0;
            for (int x = 10; x < N - 10; x++) for (int z = 10; z < N - 10; z++) {
                if (low[x - 1][z] != low[x][z]) { all++; if (x % 8 == 0) g8++; }
                if ((fr[x - 1][z] >= 0.30) != (fr[x][z] >= 0.30)) { fall++; if (x % 8 == 0) f8++; }
                if (!low[x][z]) paintedLow++;
            }
            if (mode == 1) for (double g : new double[] {22, 21, 20, 19, 18}) {
                int open = 0;
                for (int x = 10; x < N - 10; x++) for (int z = 10; z < N - 10; z++) {
                    double own = HeightCache.smooth(cell, x, z);
                    int i = Math.floorDiv(x - 4, CELL), j = Math.floorDiv(z - 4, CELL);
                    double fx = (x - 4 - i * CELL) / (double) CELL, fz = (z - 4 - j * CELL) / (double) CELL;
                    Relief r00 = cellRelief.apply(i, j), r10 = cellRelief.apply(i + 1, j), r01 = cellRelief.apply(i, j + 1), r11 = cellRelief.apply(i + 1, j + 1);
                    double pk = (r00.peak() * (1 - fx) + r10.peak() * fx) * (1 - fz) + (r01.peak() * (1 - fx) + r11.peak() * fx) * fz;
                    double ft = (r00.foot() * (1 - fx) + r10.foot() * fx) * (1 - fz) + (r01.foot() * (1 - fx) + r11.foot() * fx) * fz;
                    if (!new Relief(pk, ft).tooLow(own, g)) open++;
                }
                System.out.printf("   blended gate %.0f: open on %.1f%%%n", g, 100.0 * open / ((N - 20) * (N - 20)));
            }
            System.out.printf("%s: relief-gate edges on an 8-grid line %.0f%% (%d edges, random ~12%%); 0.30-fraction line edges on 8-grid %.0f%% (%d); gate open on %.0f%% of columns%n",
                mode == 0 ? "per-cell relief (current)" : "blended relief          ", 100.0 * g8 / Math.max(1, all), all, 100.0 * f8 / Math.max(1, fall), fall, 100.0 * paintedLow / ((N - 20) * (N - 20)));
        }
    }
}
