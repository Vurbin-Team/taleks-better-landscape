package taleksbetterlandscape;
import java.util.Random;
public class CoveBoundsCheck {
    public static void main(String[] args) {
        int W = CoveMath.W, placed = 0, leaking = 0, cols = 0, worst = 16, cut = 0, step = 0;
        for (int seed = 0; seed < 40000; seed++) {
            Random r = new Random(seed);
            double ang = r.nextDouble() * Math.PI * 2, nx = Math.cos(ang), nz = Math.sin(ang);
            double off = r.nextDouble() * 16 - 8, amp = r.nextDouble() * 4, f = 0.05 + r.nextDouble() * 0.2;
            int h = 63 + r.nextInt(6);
            boolean[][] water = new boolean[W][W], known = new boolean[W][W];
            int[][] top = new int[W][W];
            for (int i = 0; i < W; i++) for (int j = 0; j < W; j++) {
                double d = (i - 40) * nx + (j - 40) * nz - off + amp * Math.sin(((i - 40) * -nz + (j - 40) * nx) * f);
                water[i][j] = d > 0; known[i][j] = true; top[i][j] = d > 0 ? 55 : h;
            }
            boolean[][] sea = CoveMath.seaMask(water, known, 300);
            int[][] edge = CoveMath.distToUnknown(known);
            CoveMath.Site s = CoveMath.findSite(0, 0, 32, 32, water, known, sea, top, edge, r::nextInt, (a, b, c, d) -> true, null);
            if (s == null) continue;
            placed++;
            CoveMath.Plan p = CoveMath.plan(r.nextLong(), 0, 0, top, water, known, edge, s, 6 + r.nextInt(5));
            for (int k = CoveMath.WRITE_MIN; k < W; k++) {
                if (p.kind[16][k] == CoveMath.TERRAIN) step = Math.max(step, p.surface[16][k] - top[16][k]);
                if (p.kind[k][16] == CoveMath.TERRAIN) step = Math.max(step, p.surface[k][16] - top[k][16]);
            }
            int out = 0;
            for (int i = 0; i < W; i++) for (int j = 0; j < W; j++)
                if (p.kind[i][j] != CoveMath.NONE && (i < 16 || j < 16)) {
                    out++; worst = Math.min(worst, Math.min(i, j));
                    if (p.kind[i][j] == CoveMath.SAND) cut++;
                }
            if (out > 0) { leaking++; cols += out; }
        }
        System.out.println("placed=" + placed + " leaking=" + leaking + " avgCols=" + (leaking == 0 ? 0 : cols / leaking) + " minIndex=" + worst + " sandOutside=" + cut + " maxLiftAtLimit=" + step);
        if (placed == 0 || leaking != 0 || step > 2) throw new AssertionError("cove writes outside the 3x3 chunks or leaves a step");
    }
}
