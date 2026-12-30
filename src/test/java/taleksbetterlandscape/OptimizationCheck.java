package taleksbetterlandscape;

import java.util.Random;

/** Run: javac -d /tmp/opt src/main/java/taleksbetterlandscape/{ShelfMath,HeightCache}.java src/test/java/taleksbetterlandscape/OptimizationCheck.java && java -cp /tmp/opt taleksbetterlandscape.OptimizationCheck */
public final class OptimizationCheck {
	private static final int R = ShelfMath.R, W = 16 + 2 * R;

	public static void main(String[] args) throws Exception {
		Random rnd = new Random(1);
		for (double land : new double[] {0, 0.001, 0.02, 0.3, 1}) {
			long oldNs = 0, newNs = 0;
			for (int n = 0; n < 200; n++) {
				boolean[][] water = new boolean[W][W], known = new boolean[W][W];
				for (int i = 0; i < W; i++) {
					for (int j = 0; j < W; j++) {
						water[i][j] = rnd.nextDouble() >= land;
						known[i][j] = rnd.nextInt(10) != 0;
					}
				}
				for (int i = R; i < R + 16; i++) {
					for (int j = R; j < R + 16; j++) {
						long a = System.nanoTime();
						int o = brute(water, known, i, j);
						long b = System.nanoTime();
						int x = ShelfMath.nearestLandSq(water, known, i, j);
						newNs += System.nanoTime() - b;
						oldNs += b - a;
						if (o != x) throw new AssertionError("distance " + o + " != " + x);
					}
				}
			}
			System.out.println("land " + land + ": same result, search old/new " + oldNs / 200_000 + " / " + newNs / 200_000 + " us per chunk");
		}

		Object[] worlds = {new Object(), new Object()};
		Thread[] threads = new Thread[8];
		Throwable[] failed = {null};
		for (int t = 0; t < threads.length; t++) {
			int w = t % 2;
			threads[t] = new Thread(() -> {
				Random r = new Random(w);
				for (int n = 0; n < 500_000; n++) {
					int x = (r.nextInt(2000) - 1000) * 4, z = (r.nextInt(2000) - 1000) * 4;
					int want = w == 0 ? x / 4 + 70 : z / 4 - 30;
					int got = HeightCache.get(worlds[w], x, z, (a, b) -> w == 0 ? a / 4 + 70 : b / 4 - 30);
					if (got != want) throw new AssertionError("world " + w + ": " + got + " != " + want);
				}
			});
			threads[t].setUncaughtExceptionHandler((th, e) -> failed[0] = e);
			threads[t].start();
		}
		for (Thread t : threads) t.join();
		if (failed[0] != null) throw new AssertionError(failed[0]);
		System.out.println("height cache: two worlds, 8 threads OK");
	}

	/** the search ShoreShelfFeature used before */
	private static int brute(boolean[][] water, boolean[][] known, int i, int j) {
		int best = R * R + 1;
		for (int di = -R; di <= R; di++) {
			for (int dj = -R; dj <= R; dj++) {
				int d2 = di * di + dj * dj;
				if (d2 >= best) continue;
				int a = i + di, b = j + dj;
				if (a < 0 || b < 0 || a >= W || b >= W) continue;
				if (known[a][b] && !water[a][b]) best = d2;
			}
		}
		return best;
	}
}
