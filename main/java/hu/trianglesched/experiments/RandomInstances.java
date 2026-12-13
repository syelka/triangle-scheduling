package hu.trianglesched.experiments;

import hu.trianglesched.model.Instance;

import java.util.Random;

/**
 * Véletlen inputok generálása a kísérletekhez (rögzített seed mellett reprodukálhatók).
 */
public final class RandomInstances {

    public enum Distribution {
        /** Egyenletes egész méretek a [min, max] intervallumból. */
        UNIFORM,
        /**
         * Log-egyenletes egészek: a nagyságrendek egyenletesen oszlanak el, így gyakoribbak a
         * 2-nél nagyobb bináris fa arányú (a Greedy számára "nehéz") inputok.
         */
        LOG_UNIFORM
    }

    private final Random rnd;
    private final Distribution dist;
    private final int min;
    private final int max;

    public RandomInstances(long seed, Distribution dist, int min, int max) {
        if (min < 1 || max < min) {
            throw new IllegalArgumentException("1 <= min <= max szükséges.");
        }
        this.rnd = new Random(seed);
        this.dist = dist;
        this.min = min;
        this.max = max;
    }

    public Instance next(int n) {
        double[] p = new double[n];
        for (int i = 0; i < n; i++) {
            p[i] = switch (dist) {
                case UNIFORM -> min + rnd.nextInt(max - min + 1);
                case LOG_UNIFORM -> Math.min(max, Math.max(min,
                        Math.round(Math.exp(Math.log(min) + rnd.nextDouble() * (Math.log(max + 1.0) - Math.log(min))))));
            };
        }
        return new Instance(p);
    }
}
