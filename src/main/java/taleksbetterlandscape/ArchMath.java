package taleksbetterlandscape;

/** Shape of a small natural stone arch (no Minecraft classes, checked by ArchMathCheck). u: along the span, v: up, w: across. */
public final class ArchMath {
	/** half width of the box the arch can reach */
	public static final int E = 10;
	/** how far the legs go below the ground line */
	public static final int ROOT = 4;
	/** tube radius at the crown and at the feet */
	private static final double TOP = 1.4, FOOT = 2.6;
	private static final int STEPS = 64;
	/** the centre line, computed once: the trigonometry per block was most of the cost of an arch */
	private static final double[] COS = new double[STEPS + 1], SIN = new double[STEPS + 1];

	static {
		for (int i = 0; i <= STEPS; i++) {
			COS[i] = Math.cos(Math.PI * i / STEPS);
			SIN[i] = Math.sin(Math.PI * i / STEPS);
		}
	}

	/** @param a half distance between the legs, @param b height of the centre line, @param phase wobble so no two look alike */
	public static boolean filled(int u, int v, int w, double a, double b, double phase) {
		double wobble = 0.3 * Math.sin(u * 0.9 + phase) * Math.sin(v * 0.7 + w * 1.3 + phase);
		for (int i = 0; i <= STEPS; i++) {
			double s = SIN[i];
			double r = FOOT + (TOP - FOOT) * s + wobble; // thick feet thinning smoothly to the crown
			double du = u - a * COS[i];
			double dv = v - b * s;
			if (du * du + dv * dv + w * w <= r * r) return true;
		}
		// legs continue straight down into the ground
		double du = Math.abs(u) - a;
		double r = FOOT + wobble;
		return v < 0 && v >= -ROOT && du * du + w * w <= r * r;
	}

	private ArchMath() {
	}
}
