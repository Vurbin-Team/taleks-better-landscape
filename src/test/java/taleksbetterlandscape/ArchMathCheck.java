package taleksbetterlandscape;

import java.util.ArrayDeque;
import java.util.HashSet;

/** One piece, both legs in the ground, an open passage about 10 wide, inside the box. */
public class ArchMathCheck {
	public static void main(String[] args) {
		int e = ArchMath.E;
		for (double a = 6; a <= 7; a += 0.5) {
			for (double b = 6; b <= 8; b += 0.5) {
				for (double phase = 0; phase < 6.3; phase += 0.7) {
					HashSet<String> all = new HashSet<>();
					for (int u = -e - 1; u <= e + 1; u++) {
						for (int v = -ArchMath.ROOT; v <= 14; v++) {
							for (int w = -5; w <= 5; w++) {
								if (!ArchMath.filled(u, v, w, a, b, phase)) continue;
								check(Math.abs(u) <= e && Math.abs(w) <= e && v < 14, "leaves the box");
								all.add(u + "," + v + "," + w);
							}
						}
					}
					ArrayDeque<String> todo = new ArrayDeque<>();
					HashSet<String> seen = new HashSet<>();
					todo.add(all.iterator().next());
					while (!todo.isEmpty()) {
						String k = todo.poll();
						if (!all.contains(k) || !seen.add(k)) continue;
						String[] p = k.split(",");
						for (int d = 0; d < 6; d++) {
							int[] c = {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
							c[d / 2] += d % 2 == 0 ? 1 : -1;
							todo.add(c[0] + "," + c[1] + "," + c[2]);
						}
					}
					check(seen.size() == all.size(), "arch in pieces");
					check(all.contains((int) -a + "," + -ArchMath.ROOT + ",0") && all.contains((int) a + "," + -ArchMath.ROOT + ",0"), "leg missing");
					int width = 0;
					for (int u = 0; !ArchMath.filled(u, 1, 0, a, b, phase); u++) width = 2 * u + 1;
					check(width >= 7 && width <= 12, "passage width " + width);
					for (int v = 0; v <= 4; v++) check(!ArchMath.filled(0, v, 0, a, b, phase), "passage blocked");
				}
			}
		}
		System.out.println("arch ok");
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
