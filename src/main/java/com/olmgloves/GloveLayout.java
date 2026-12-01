package com.olmgloves;

/**
 * Works out which part of the glove each face of a claw model belongs to.
 *
 * The claw is measured in its rest pose (straight from the cache, before any
 * animation). Face indices never change while the claw animates, so the zone
 * picked for a face here stays attached to it in every animation frame - the
 * glove bends with the fingers.
 *
 * Pure maths with no RuneLite dependencies, so it can be unit tested.
 */
final class GloveLayout
{
	static final byte KEEP = 0;      // bare fingertip: original Olm colours
	static final byte BASE = 1;      // black back of hand
	static final byte PANEL = 2;     // grey camo
	static final byte HIGHLIGHT = 3; // light grey camo
	static final byte ACCENT = 4;    // white logo / slashes
	static final byte PALM = 5;      // dark palm padding
	static final byte TRIM = 6;      // grey edging (finger holes, strap edge, stitching)
	static final byte CUFF = 7;      // black wrist strap
	static final byte CUFF_TAB = 8;  // white strap tab
	static final int ZONE_COUNT = 9;

	static final class Settings
	{
		float exposure = 0.28f;   // fraction of length left bare at the fingertips
		float cuff = 0.14f;       // fraction of length used by the wrist strap
		OlmGlovesConfig.Direction direction = OlmGlovesConfig.Direction.AUTO;
		boolean flipBackAndPalm;
		boolean pattern = true;
	}

	private GloveLayout()
	{
	}

	static byte[] build(float[] vx, float[] vy, float[] vz,
		int[] f1, int[] f2, int[] f3, int faceCount, Settings s)
	{
		byte[] zones = new byte[faceCount];
		int vertexCount = Math.min(vx.length, Math.min(vy.length, vz.length));
		if (faceCount == 0 || vertexCount < 4)
		{
			return zones;
		}

		// Only use vertices that faces actually reference.
		boolean[] used = new boolean[vertexCount];
		for (int f = 0; f < faceCount; f++)
		{
			mark(used, f1[f]);
			mark(used, f2[f]);
			mark(used, f3[f]);
		}

		// Centre of mass
		double mx = 0, my = 0, mz = 0;
		int n = 0;
		for (int i = 0; i < vertexCount; i++)
		{
			if (used[i])
			{
				mx += vx[i];
				my += vy[i];
				mz += vz[i];
				n++;
			}
		}
		if (n < 4)
		{
			return zones;
		}
		mx /= n;
		my /= n;
		mz /= n;

		// Covariance -> principal axes. For a hand: longest = wrist->fingertips,
		// middle = across the knuckles, shortest = palm->back of hand.
		double[][] cov = new double[3][3];
		for (int i = 0; i < vertexCount; i++)
		{
			if (!used[i])
			{
				continue;
			}
			double[] d = {vx[i] - mx, vy[i] - my, vz[i] - mz};
			for (int a = 0; a < 3; a++)
			{
				for (int b = 0; b < 3; b++)
				{
					cov[a][b] += d[a] * d[b];
				}
			}
		}
		double[][] axes = principalAxes(cov); // rows: longest, middle, shortest
		double[] along = axes[0];
		double[] across = axes[1];
		double[] thick = axes[2];

		// OSRS models have y pointing down, so "up" is -y. Assume the back of
		// the hand is the side facing up in the rest pose.
		if (thick[1] > 0)
		{
			negate(thick);
		}
		if (s.flipBackAndPalm)
		{
			negate(thick);
		}

		// Project vertices
		double[] pu = new double[vertexCount];
		double[] pw = new double[vertexCount];
		double[] ph = new double[vertexCount];
		double uMin = Double.MAX_VALUE, uMax = -Double.MAX_VALUE, wAbs = 1e-6;
		for (int i = 0; i < vertexCount; i++)
		{
			if (!used[i])
			{
				continue;
			}
			double x = vx[i] - mx, y = vy[i] - my, z = vz[i] - mz;
			pu[i] = x * along[0] + y * along[1] + z * along[2];
			pw[i] = x * across[0] + y * across[1] + z * across[2];
			ph[i] = x * thick[0] + y * thick[1] + z * thick[2];
			uMin = Math.min(uMin, pu[i]);
			uMax = Math.max(uMax, pu[i]);
			wAbs = Math.max(wAbs, Math.abs(pw[i]));
		}
		double uRange = Math.max(uMax - uMin, 1e-6);

		boolean flip;
		switch (s.direction)
		{
			case NORMAL:
				flip = false;
				break;
			case FLIPPED:
				flip = true;
				break;
			default:
				flip = lowEndIsFingertips(pu, pw, used, uMin, uRange);
		}

		// Mid-thickness per slice along the hand, so curled fingers still split
		// correctly into back / palm.
		final int bins = 12;
		double[] binSum = new double[bins];
		int[] binCount = new int[bins];
		for (int i = 0; i < vertexCount; i++)
		{
			if (used[i])
			{
				int b = bin(t(pu[i], uMin, uRange, flip), bins);
				binSum[b] += ph[i];
				binCount[b]++;
			}
		}

		float bareStart = 1f - s.exposure;
		for (int f = 0; f < faceCount; f++)
		{
			int a = f1[f], b = f2[f], c = f3[f];
			if (!valid(a, vertexCount) || !valid(b, vertexCount) || !valid(c, vertexCount))
			{
				continue;
			}
			double t = t((pu[a] + pu[b] + pu[c]) / 3, uMin, uRange, flip);
			double side = (pw[a] + pw[b] + pw[c]) / 3 / wAbs; // -1..1 across the hand
			double h = (ph[a] + ph[b] + ph[c]) / 3;
			int bi = bin(t, bins);
			double mid = binCount[bi] > 0 ? binSum[bi] / binCount[bi] : 0;
			boolean back = h >= mid;
			zones[f] = zoneFor(t, side, back, bareStart, s);
		}
		return zones;
	}

	/**
	 * The fingertip end of a hand is wider (spread fingers + claws) than the
	 * wrist. Returns true if the low-u end is the wider one.
	 */
	private static boolean lowEndIsFingertips(double[] pu, double[] pw, boolean[] used, double uMin, double uRange)
	{
		double lowMin = Double.MAX_VALUE, lowMax = -Double.MAX_VALUE;
		double highMin = Double.MAX_VALUE, highMax = -Double.MAX_VALUE;
		for (int i = 0; i < pu.length; i++)
		{
			if (!used[i])
			{
				continue;
			}
			double t = (pu[i] - uMin) / uRange;
			if (t < 0.3)
			{
				lowMin = Math.min(lowMin, pw[i]);
				lowMax = Math.max(lowMax, pw[i]);
			}
			else if (t > 0.7)
			{
				highMin = Math.min(highMin, pw[i]);
				highMax = Math.max(highMax, pw[i]);
			}
		}
		double lowWidth = lowMax - lowMin;
		double highWidth = highMax - highMin;
		return lowWidth > highWidth;
	}

	/**
	 * The pattern, in hand coordinates.
	 * t: 0 = wrist, 1 = fingertip. side: -1..1 across the knuckles.
	 * Loosely follows the reference photo: black body, diagonal grey camo
	 * panels with white slashes, a white logo triangle, black strap with a
	 * white tab, grey-edged finger holes, dark palm with a stitch line.
	 */
	static byte zoneFor(double t, double side, boolean back, float bareStart, Settings s)
	{
		if (t >= bareStart)
		{
			return KEEP;
		}
		if (t >= bareStart - 0.045)
		{
			return TRIM;
		}

		float cuff = s.cuff;
		if (t <= cuff)
		{
			if (t > cuff - 0.025)
			{
				return TRIM;
			}
			if (back && side > 0.2 && t < cuff * 0.75)
			{
				return CUFF_TAB;
			}
			return CUFF;
		}

		// 0..1 over the main body of the glove
		double r = (t - cuff) / Math.max(bareStart - 0.045 - cuff, 1e-6);

		if (!back)
		{
			if (s.pattern && Math.abs(side) < 0.07 && r > 0.1 && r < 0.85)
			{
				return TRIM; // palm stitching
			}
			return PALM;
		}

		if (!s.pattern)
		{
			return BASE;
		}

		// White logo triangle, a little off-centre like the "R" mark
		double lx = side + 0.15;
		if (r > 0.12 && r < 0.42 && Math.abs(lx) < (r - 0.12) * 0.9)
		{
			return ACCENT;
		}

		// Diagonal camo bands running from the thumb side to the little finger
		double d1 = r + 0.5 * side;
		if (d1 > 0.58 && d1 < 0.72)
		{
			return PANEL;
		}
		if (d1 >= 0.72 && d1 < 0.77 && side > -0.1)
		{
			return ACCENT;
		}
		if (d1 > 0.86 && d1 < 0.98)
		{
			return HIGHLIGHT;
		}

		// Side panel along the knuckle edge
		double d2 = r - 0.6 * side;
		if (side > 0.25 && d2 > -0.25 && d2 < -0.05)
		{
			return PANEL;
		}
		if (side < -0.55 && r > 0.3)
		{
			return HIGHLIGHT;
		}
		return BASE;
	}

	private static double t(double u, double uMin, double uRange, boolean flip)
	{
		double t = (u - uMin) / uRange;
		return flip ? 1 - t : t;
	}

	private static int bin(double t, int bins)
	{
		return Math.max(0, Math.min(bins - 1, (int) (t * bins)));
	}

	private static boolean valid(int i, int n)
	{
		return i >= 0 && i < n;
	}

	private static void mark(boolean[] used, int i)
	{
		if (i >= 0 && i < used.length)
		{
			used[i] = true;
		}
	}

	private static void negate(double[] v)
	{
		for (int i = 0; i < v.length; i++)
		{
			v[i] = -v[i];
		}
	}

	/**
	 * Eigenvectors of a symmetric 3x3 matrix (Jacobi), sorted by descending
	 * eigenvalue. Returned as rows.
	 */
	static double[][] principalAxes(double[][] m)
	{
		double[][] a = {m[0].clone(), m[1].clone(), m[2].clone()};
		double[][] v = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
		for (int sweep = 0; sweep < 50; sweep++)
		{
			double off = Math.abs(a[0][1]) + Math.abs(a[0][2]) + Math.abs(a[1][2]);
			if (off < 1e-9)
			{
				break;
			}
			for (int p = 0; p < 2; p++)
			{
				for (int q = p + 1; q < 3; q++)
				{
					if (Math.abs(a[p][q]) < 1e-12)
					{
						continue;
					}
					double theta = (a[q][q] - a[p][p]) / (2 * a[p][q]);
					double tt = Math.signum(theta) / (Math.abs(theta) + Math.sqrt(theta * theta + 1));
					if (theta == 0)
					{
						tt = 1;
					}
					double c = 1 / Math.sqrt(tt * tt + 1);
					double sn = tt * c;
					for (int k = 0; k < 3; k++)
					{
						double akp = a[k][p], akq = a[k][q];
						a[k][p] = c * akp - sn * akq;
						a[k][q] = sn * akp + c * akq;
					}
					for (int k = 0; k < 3; k++)
					{
						double apk = a[p][k], aqk = a[q][k];
						a[p][k] = c * apk - sn * aqk;
						a[q][k] = sn * apk + c * aqk;
					}
					for (int k = 0; k < 3; k++)
					{
						double vkp = v[k][p], vkq = v[k][q];
						v[k][p] = c * vkp - sn * vkq;
						v[k][q] = sn * vkp + c * vkq;
					}
				}
			}
		}
		Integer[] order = {0, 1, 2};
		java.util.Arrays.sort(order, (x, y) -> Double.compare(a[y][y], a[x][x]));
		double[][] out = new double[3][3];
		for (int r = 0; r < 3; r++)
		{
			int col = order[r];
			for (int k = 0; k < 3; k++)
			{
				out[r][k] = v[k][col];
			}
		}
		return out;
	}
}
