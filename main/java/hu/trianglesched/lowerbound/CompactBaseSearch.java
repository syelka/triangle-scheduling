package hu.trianglesched.lowerbound;

import java.math.BigInteger;
import java.util.Random;

/**
 * Új tömör alapsorozatok keresése szimulált hűtéssel.
 *
 * <p>A keresési tér: m hosszú, g egységű tömör sorozatok, az első elem m · g, a többi egész az
 * [g, (m - t) · g] intervallumból úgy, hogy bármely két, u - t távolságú elem közül a kisebbik
 * legfeljebb (u - t) · g legyen, és legyen g méretű elem. A célfüggvény a bázis k-szoros
 * beágyazásán a résösszeg szerinti Greedy és az optimum aránya ({@link CompressedGreedy}),
 * amely a nagy k-ra a bázissal elérhető alsó korlát határértékét közelíti.
 */
public final class CompactBaseSearch {

    /**
     * @param base      a legjobb talált bázis
     * @param objective a célfüggvény értéke (az arány a k-szoros beágyazáson)
     * @param depth     a célfüggvény beágyazási mélysége
     * @param steps     a kiértékelt lépések száma
     */
    public record Result(CompactBase base, double objective, int depth, int steps) {
    }

    private final Random rnd;
    private final int depth;
    private final int iterations;
    private final double temperature;

    /**
     * @param seed        a véletlenszám-generátor kezdőértéke
     * @param depth       a célfüggvény beágyazási mélysége (k)
     * @param iterations  lépések száma
     * @param temperature kezdeti hőmérséklet (0: tiszta hegymászás)
     */
    public CompactBaseSearch(long seed, int depth, int iterations, double temperature) {
        this.rnd = new Random(seed);
        this.depth = depth;
        this.iterations = iterations;
        this.temperature = temperature;
    }

    /** A bázis k-szoros beágyazásán mért arány. */
    public static double objective(long[] seq, int depth) {
        SizeMultiset x = SizeMultiset.of(seq);
        SizeMultiset y = x;
        for (int k = 1; k < depth; k++) {
            y = y.nest(x);
        }
        BigInteger gr = CompressedGreedy.gapSumMakespan(y);
        return CompressedGreedy.ratio(gr, y.size().multiply(y.min()));
    }

    /** Keresés a megadott tömör kezdősorozatból. */
    public Result search(String name, CompactBase start) {
        long[] cur = start.timeSequence();
        long g = start.unit();
        int m = cur.length;
        double curVal = objective(cur, depth);
        long[] best = cur.clone();
        double bestVal = curVal;
        int steps = 0;
        for (int it = 0; it < iterations; it++) {
            long[] cand = cur.clone();
            int changes = rnd.nextInt(4) == 0 ? 2 : 1;
            for (int c = 0; c < changes; c++) {
                int t = 1 + rnd.nextInt(m - 1);
                long hi = upper(cand, t, g);
                if (hi < g) {
                    continue;
                }
                cand[t] = g + (long) rnd.nextInt((int) Math.min(Integer.MAX_VALUE - 1, hi - g + 1));
            }
            if (CompactBase.violation(cand) != null) {
                continue;
            }
            steps++;
            double v = objective(cand, depth);
            double temp = temperature * (1.0 - (double) it / iterations);
            if (v >= curVal || (temp > 0 && rnd.nextDouble() < Math.exp((v - curVal) / temp))) {
                cur = cand;
                curVal = v;
                if (v > bestVal) {
                    bestVal = v;
                    best = cand.clone();
                }
            }
        }
        return new Result(new CompactBase(name, best), bestVal, depth, steps);
    }

    /** A t. elem legnagyobb megengedett értéke a többi elem mellett. */
    private static long upper(long[] seq, int t, long g) {
        long hi = (seq.length - t) * g;
        for (int u = 0; u < seq.length; u++) {
            long dist = Math.abs(u - t) * g;
            if (u != t && seq[u] > dist) {
                hi = Math.min(hi, dist);
            }
        }
        return hi;
    }
}
