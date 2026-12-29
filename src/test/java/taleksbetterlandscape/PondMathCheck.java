package taleksbetterlandscape;

/** javac -d /tmp/pond src/main/java/taleksbetterlandscape/PondMath.java src/test/java/taleksbetterlandscape/PondMathCheck.java && java -cp /tmp/pond taleksbetterlandscape.PondMathCheck */
public final class PondMathCheck {
	public static void main(String[] args) {
		int minW = 99, maxW = 0;
		for (int r = PondMath.MIN_R; r <= PondMath.MAX_R; r++) {
			for (double p1 = 0; p1 < 6.28; p1 += 0.3) {
				for (double p2 = 0; p2 < 6.28; p2 += 0.3) {
					int x0 = 99, x1 = -99;
					for (int x = -15; x <= 15; x++) {
						for (int z = -15; z <= 15; z++) {
							int d = PondMath.depth(x, z, r, p1, p2);
							if (d < 0 || d > 3) throw new AssertionError("depth " + d);
							if (d == 0) continue;
							if (Math.abs(x) > 11 || Math.abs(z) > 11) throw new AssertionError("pond too wide");
							x0 = Math.min(x0, x);
							x1 = Math.max(x1, x);
						}
					}
					minW = Math.min(minW, x1 - x0 + 1);
					maxW = Math.max(maxW, x1 - x0 + 1);
				}
			}
		}
		System.out.println("OK, width " + minW + ".." + maxW);
	}
}
