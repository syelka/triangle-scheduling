package hu.trianglesched.model;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Egy ütemezés: minden munkához egy s_j kezdési idő (a j index az {@link Instance} csökkenő
 * sorrendjére vonatkozik). A makespan max_j (s_j + p_j); az ütemezés megengedett, ha minden
 * i != j párra |s_i - s_j| &gt;= min(p_i, p_j).
 */
public final class Schedule {

    private final Instance instance;
    private final double[] start;

    public Schedule(Instance instance, double[] start) {
        if (start.length != instance.n()) {
            throw new IllegalArgumentException("A kezdési idők száma nem egyezik a munkák számával.");
        }
        this.instance = instance;
        this.start = start.clone();
    }

    /**
     * Adott időrendi sorrendhez a legkorábbi kezdésű (és így az adott sorrend mellett minimális
     * makespanű) ütemezés: s_b = max_{a előbb van, mint b} (s_a + min(p_a, p_b)).
     * A CPLEX által visszaadott (tűréssel megengedett) kezdési időkből így kapunk pontos,
     * numerikus hibától mentes ütemezést. Idő: O(n · különböző méretek száma).
     *
     * @param order a munkák indexei időrendben (permutáció)
     */
    public static Schedule earliestStarts(Instance instance, int[] order) {
        double[] q = instance.distinctSizes();
        double[] lastStart = new double[q.length];
        Arrays.fill(lastStart, Double.NEGATIVE_INFINITY);
        Map<Double, Integer> classOf = new HashMap<>();
        for (int c = 0; c < q.length; c++) {
            classOf.put(q[c], c);
        }
        double[] start = new double[instance.n()];
        for (int job : order) {
            double p = instance.p(job);
            double s = 0.0;
            for (int c = 0; c < q.length; c++) {
                if (lastStart[c] != Double.NEGATIVE_INFINITY) {
                    s = Math.max(s, lastStart[c] + Math.min(q[c], p));
                }
            }
            start[job] = s;
            lastStart[classOf.get(p)] = s;
        }
        return new Schedule(instance, start);
    }

    public Instance instance() {
        return instance;
    }

    public double start(int job) {
        return start[job];
    }

    public double[] starts() {
        return start.clone();
    }

    /** A valódi makespan: max_j (s_j + p_j). */
    public double makespan() {
        double m = 0;
        for (int j = 0; j < start.length; j++) {
            m = Math.max(m, start[j] + instance.p(j));
        }
        return m;
    }

    /** A munkák indexei kezdési idő szerint növekvő sorrendben. */
    public int[] timeOrder() {
        return IntStream.range(0, start.length).boxed()
                .sorted(Comparator.comparingDouble((Integer j) -> start[j]).thenComparingInt(j -> j))
                .mapToInt(Integer::intValue).toArray();
    }

    /**
     * Megengedettség ellenőrzése O(n log n) időben: a munkákat méret szerint csökkenő sorrendben
     * vesszük, és minden új munkánál elég a már felvett (nem kisebb) munkák közül a kezdési idő
     * szerinti két szomszédot nézni, mert ezekre min(p_i, p_j) = p_j.
     *
     * @param tol numerikus tolerancia (egész inputnál 0 is megadható)
     */
    public boolean isFeasible(double tol) {
        return firstViolation(tol) == null;
    }

    /** Az első megsértett pár leírása, vagy {@code null}, ha az ütemezés megengedett. */
    public String firstViolation(double tol) {
        TreeMap<Double, Integer> placed = new TreeMap<>();
        for (int j = 0; j < start.length; j++) { // a munkák már méret szerint csökkenő sorrendben vannak
            if (start[j] < -tol) {
                return "a(z) " + j + ". munka negatív időpontban kezdődik";
            }
            double pj = instance.p(j);
            Map.Entry<Double, Integer> lo = placed.floorEntry(start[j]);
            Map.Entry<Double, Integer> hi = placed.ceilingEntry(start[j]);
            if (lo != null && start[j] - lo.getKey() < pj - tol) {
                return violation(lo.getValue(), j);
            }
            if (hi != null && hi.getKey() - start[j] < pj - tol) {
                return violation(hi.getValue(), j);
            }
            placed.put(start[j], j);
        }
        return null;
    }

    private String violation(int i, int j) {
        return String.format("|s_%d - s_%d| = %s < min(p_%d, p_%d) = %s", i, j,
                Instance.format(Math.abs(start[i] - start[j])), i, j,
                Instance.format(Math.min(instance.p(i), instance.p(j))));
    }

    /** Az ütemezés munkái időrendben, pl. {@code 8@0, 3@3, 2@5, 2@7}. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (int j : timeOrder()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(Instance.format(instance.p(j))).append('@').append(Instance.format(start[j]));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "Schedule[makespan=" + Instance.format(makespan()) + ", " + describe() + "]";
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Schedule s && s.instance.equals(instance) && Arrays.equals(s.start, start);
    }

    @Override
    public int hashCode() {
        return 31 * instance.hashCode() + Arrays.hashCode(start);
    }
}
