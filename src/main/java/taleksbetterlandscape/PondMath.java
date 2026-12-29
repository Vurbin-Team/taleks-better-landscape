package taleksbetterlandscape;

/** Shape of a small pond (pure Java): wobbly outline, bowl-shaped floor. */
public final class PondMath {
	public static final int MIN_R = 4, MAX_R = 7;

	/** Highest ground allowed at this distance from the water, relative to the water block. */
	public static int bankHeight(double dist) {
		return dist < 1.5 ? 0 : dist < 3.5 ? 1 : 2;
	}

	/** Water depth at offset (dx, dz) from the centre, 0 = outside the pond. p1, p2 are random phases. */
	public static int depth(int dx, int dz, int r, double p1, double p2) {
		double a = Math.atan2(dz, dx);
		double edge = r * (1 + 0.22 * Math.sin(2 * a + p1) + 0.16 * Math.sin(3 * a + p2) + 0.12 * Math.sin(5 * a + 3 * p1 + p2));
		double d = Math.sqrt(dx * dx + dz * dz) / edge;
		if (d >= 1) return 0;
		int max = r < 6 ? 2 : 3;
		return Math.min(max, 1 + (int) ((1 - d) * max));
	}
}
