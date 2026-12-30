package taleksbetterlandscape;

import java.util.Map;
import java.util.Random;
import java.util.function.IntBinaryOperator;

/** javac -d /tmp/brook src/main/java/taleksbetterlandscape/BrookPlan.java src/test/java/taleksbetterlandscape/BrookPlanCheck.java && java -cp /tmp/brook taleksbetterlandscape.BrookPlanCheck */
public final class BrookPlanCheck {
	public static void main(String[] args) {
		run("flat", (x, z) -> 80);
		run("gentle 0.3", (x, z) -> 100 - (int) Math.floor(0.3 * x));
		run("slope 0.6", (x, z) -> 100 - (int) Math.floor(0.6 * x + 0.1 * Math.abs(z)));
		run("slope 1.0", (x, z) -> 100 - x);
		run("cliff", (x, z) -> 100 - (int) Math.floor(0.4 * x) - (x > 8 ? 9 : 0));
		run("bumpy", (x, z) -> 100 - (int) Math.floor(0.6 * x + 1.5 * Math.sin(x * 0.7) + 1.5 * Math.cos(z * 0.5)));
	}

	private static void run(String name, IntBinaryOperator ground) {
		int made = 0, cells = 0;
		for (int seed = 0; seed < 500; seed++) {
			Map<Long, BrookPlan.Water> m = BrookPlan.plan(ground, 0, 0, -12, -12, 27, 27, new Random(seed));
			if (m.isEmpty()) continue;
			made++;
			cells += m.size();
			m.forEach((k, w) -> {
				int x = BrookPlan.x(k), z = BrookPlan.z(k);
				if (x < -15 || x > 30 || z < -15 || z > 30) throw new AssertionError("outside " + x + " " + z);
				for (int[] s : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					if (!m.containsKey(BrookPlan.key(x + s[0], z + s[1]))
							&& w.level() - ground.applyAsInt(x + s[0], z + s[1]) > BrookPlan.MAX_LEVEE) throw new AssertionError("leak");
				}
			});
		}
		System.out.println(name + ": " + made + "/500, cells " + (made == 0 ? 0 : cells / made));
	}
}
