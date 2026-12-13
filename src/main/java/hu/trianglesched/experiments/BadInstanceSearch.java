package hu.trianglesched.experiments;

import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.model.Instance;

import java.util.Random;

/**
 * Rossz inputok keresése kis n-re véletlen újraindításos hegymászó kereséssel.
 *
 * <p>A véletlen inputokon a Greedy szinte mindig optimális, ezért a rossz esetek mintavétellel nem
 * találhatók meg. A keresés egy véletlen egész inputból indul, és lépésenként egy-egy méretet
 * módosít; a módosítást megtartja, ha a Greedy / OPT arány nem csökken. Az optimumot minden
 * lépésben a {@link BruteForceSolver} számolja ki pontosan, ezért a módszer csak kis n-re
 * (kb. n &lt;= 10) használható.
 *
 * <p>A vizsgált algoritmus a Dürr-féle Greedy (első maximális rés, valódi makespan), tehát a talált
 * inputokon a hiba nem a döntetlen-kezelés megválasztásán múlik.
 */
public final class BadInstanceSearch {

    /**
     * @param instance    a talált input
     * @param greedy      a Greedy makespanje
     * @param optimum     az optimum
     * @param evaluations a kiértékelt inputok száma
     */
    public record Found(Instance instance, double greedy, double optimum, int evaluations) {
        public double ratio() {
            return greedy / optimum;
        }
    }

    private final Random rnd;
    private final int maxSize;
    private final int iterations;
    private final long nodeLimit;
    private final GreedyScheduler greedy = new GreedyScheduler();

    /**
     * @param seed       a véletlenszám-generátor kezdőértéke
     * @param maxSize    a méretek felső határa (egészek 1-től maxSize-ig)
     * @param iterations lépések száma egy keresésben
     */
    public BadInstanceSearch(long seed, int maxSize, int iterations) {
        this.rnd = new Random(seed);
        this.maxSize = maxSize;
        this.iterations = iterations;
        this.nodeLimit = 2_000_000L;
    }

    /** Egy keresés véletlen kezdőpontból. */
    public Found search(int n) {
        int[] current = new int[n];
        double currentRatio = -1;
        double currentGreedy = 0;
        double currentOpt = 0;
        int evaluations = 0;
        while (currentRatio < 0) { // kezdőpont, amelynek az optimuma bizonyítható
            for (int i = 0; i < n; i++) {
                current[i] = 1 + rnd.nextInt(maxSize);
            }
            double[] value = evaluate(current);
            evaluations++;
            if (value != null) {
                currentGreedy = value[0];
                currentOpt = value[1];
                currentRatio = currentGreedy / currentOpt;
            }
        }
        for (int it = 0; it < iterations; it++) {
            int[] candidate = mutate(current);
            double[] value = evaluate(candidate);
            evaluations++;
            if (value == null) {
                continue;
            }
            double ratio = value[0] / value[1];
            if (ratio >= currentRatio) { // az oldalirányú lépés megengedett (fennsíkok bejárása)
                current = candidate;
                currentRatio = ratio;
                currentGreedy = value[0];
                currentOpt = value[1];
            }
        }
        double[] sizes = new double[n];
        for (int i = 0; i < n; i++) {
            sizes[i] = current[i];
        }
        return new Found(new Instance(sizes), currentGreedy, currentOpt, evaluations);
    }

    /** {Greedy, OPT}, vagy null, ha az optimum a csomópontkorláton belül nem bizonyítható. */
    private double[] evaluate(int[] sizes) {
        double[] p = new double[sizes.length];
        for (int i = 0; i < p.length; i++) {
            p[i] = sizes[i];
        }
        Instance inst = new Instance(p);
        BruteForceSolver.Result r = new BruteForceSolver(nodeLimit).solve(inst);
        if (!r.optimal()) {
            return null;
        }
        return new double[]{greedy.run(inst).makespan(), r.makespan()};
    }

    private int[] mutate(int[] sizes) {
        int[] c = sizes.clone();
        int i = rnd.nextInt(c.length);
        switch (rnd.nextInt(4)) {
            case 0 -> c[i] += rnd.nextBoolean() ? 1 : -1;            // kis lépés
            case 1 -> c[i] += rnd.nextInt(7) - 3;                     // közepes lépés
            case 2 -> c[i] = 1 + rnd.nextInt(maxSize);                // új véletlen érték
            default -> c[i] = c[rnd.nextInt(c.length)];               // egy másik méret másolása
        }
        c[i] = Math.max(1, Math.min(maxSize, c[i]));
        return c;
    }
}
