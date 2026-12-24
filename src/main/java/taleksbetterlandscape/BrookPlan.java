package taleksbetterlandscape;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntBinaryOperator;

/**
 * Plans a mountain brook (pure Java): it follows the slope down, the water level only goes down,
 * drops become steps or waterfalls with a bowl below, the end is a pool.
 */
public final class BrookPlan {
	/** a water column: from level down, depth blocks */
	public record Water(int level, int depth) {}

	public static final int MIN_DROP = 8, MIN_SAMPLES = 14, MAX_FALL = 15, MAX_CUT = 4, MAX_LEVEE = 2;
	private static final int[][] DIRS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	public static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xffffffffL);
	}

	public static int x(long key) {
		return (int) (key >> 32);
	}

	public static int z(long key) {
		return (int) key;
	}

	/**
	 * @param ground height of the top solid block; only asked inside min..max (plus one block around)
	 * @return water columns, or an empty map if there is no good brook here
	 */
	public static Map<Long, Water> plan(IntBinaryOperator ground, int startX, int startZ, int minX, int minZ, int maxX, int maxZ, Random random) {
		// 1. centre line, one sample per block
		List<int[]> line = new ArrayList<>(); // x, z, level
		int px = startX, pz = startZ, dx = 0, dz = 0;
		int level = ground.applyAsInt(px, pz);
		int top = level;
		line.add(new int[] {px, pz, level});
		for (int step = 0; step < 24; step++) {
			int[] best = null;
			double bestScore = Double.MAX_VALUE;
			for (int[] d : DIRS) {
				if (d[0] * dx + d[1] * dz < 0 || (step > 0 && d[0] == -dx && d[1] == -dz)) continue;
				int x = px + 2 * d[0], z = pz + 2 * d[1];
				if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
				int h = ground.applyAsInt(x, z);
				double score = h + random.nextDouble() * 1.5;
				if (h <= level + 2 && level - h <= MAX_FALL && score < bestScore) {
					bestScore = score;
					best = d;
				}
			}
			if (best == null) break;
			dx = best[0];
			dz = best[1];
			for (int i = 0; i < 2; i++) {
				px += dx;
				pz += dz;
				level = Math.min(level, ground.applyAsInt(px, pz));
				line.add(new int[] {px, pz, level});
			}
		}
		if (line.size() < MIN_SAMPLES || top - level < MIN_DROP) return Map.of();

		// 2. widen: narrow at the spring, wider below, bowls under drops and at the end
		Map<Long, Water> cells = new LinkedHashMap<>();
		for (int i = 0; i < line.size(); i++) {
			int[] s = line.get(i);
			boolean end = i == line.size() - 1;
			boolean bowl = end || (i > 0 && line.get(i - 1)[2] > s[2]);
			double r = end ? 3 : bowl ? 2 : 0.9 + 1.0 * i / line.size();
			for (int a = -3; a <= 3; a++) {
				for (int b = -3; b <= 3; b++) {
					if (a * a + b * b > r * r) continue;
					int x = s[0] + a, z = s[1] + b;
					int g = ground.applyAsInt(x, z);
					if (g - s[2] > MAX_CUT || s[2] - g > MAX_LEVEE) continue;
					cells.putIfAbsent(key(x, z), new Water(s[2], bowl ? 2 : 1));
				}
			}
		}

		// 3. drop every column that would spill where a low bank cannot hold it
		boolean changed = true;
		while (changed) {
			changed = cells.entrySet().removeIf(e -> {
				for (int[] side : SIDES) {
					int x = x(e.getKey()) + side[0], z = z(e.getKey()) + side[1];
					if (!cells.containsKey(key(x, z)) && e.getValue().level() - ground.applyAsInt(x, z) > MAX_LEVEE) return true;
				}
				return false;
			});
		}
		// the brook must still be in one piece
		for (int[] s : line) {
			if (!cells.containsKey(key(s[0], s[1]))) return Map.of();
		}
		return cells;
	}
}
