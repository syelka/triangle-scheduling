package hu.trianglesched.greedy;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.ArrayList;
import java.util.List;

/**
 * A Greedy algoritmus egyszerű, a definíciót szó szerint követő megvalósítása (O(n^2)).
 *
 * <p>Dürr et al. (2018), 3. definíció / Balogh et al. (2024), 2. fejezet:
 * <ol>
 *   <li>A munkák méret szerint csökkenő sorrendben érkeznek; az 1. munka a 0 időpontban kezdődik.</li>
 *   <li>Minden további j munkát a legnagyobb résbe tesszük. Ha a rés s_i-nél kezdődik és x hosszú,
 *       akkor s_j = s_i + p_j.</li>
 *   <li>Ha 2 p_j &gt; x, akkor a rés utáni összes munkát 2 p_j - x-szel későbbre toljuk.</li>
 * </ol>
 *
 * <p>Ez az osztály a dolgozatban jól bemutatható, és a gyors {@link GreedyScheduler}
 * ellenőrzésére szolgál; nagy inputokra a {@link GreedyScheduler}-t érdemes használni.
 */
public final class ReferenceGreedy {

    private final TieBreak tieBreak;
    private final LastGapMode mode;

    public ReferenceGreedy(TieBreak tieBreak, LastGapMode mode) {
        this.tieBreak = tieBreak;
        this.mode = mode;
    }

    public GreedyResult run(Instance inst) {
        int n = inst.n();
        double[] s = new double[n];
        List<Integer> order = new ArrayList<>(); // munkák időrendben
        order.add(0);
        s[0] = 0;
        double end = inst.p(0); // SUM_OF_GAPS módban: a rések összege

        for (int j = 1; j < n; j++) {
            double pj = inst.p(j);
            int k = order.size();

            // rések hossza időrendben; az utolsó rés a makespanig tart
            double[] gaps = new double[k];
            for (int t = 0; t < k - 1; t++) {
                gaps[t] = s[order.get(t + 1)] - s[order.get(t)];
            }
            double currentEnd = mode == LastGapMode.ACTUAL ? actualMakespan(inst, s, order) : end;
            gaps[k - 1] = currentEnd - s[order.get(k - 1)];

            // a legnagyobb rés kiválasztása
            int chosen = -1;
            for (int t = 0; t < k; t++) {
                if (chosen < 0 || gaps[t] > gaps[chosen]
                        || (gaps[t] == gaps[chosen] && tieBreak == TieBreak.LAST)) {
                    chosen = t;
                }
            }
            double x = gaps[chosen];
            int i = order.get(chosen);

            // beszúrás és a későbbi munkák eltolása
            s[j] = s[i] + pj;
            double delta = Math.max(0.0, 2 * pj - x);
            for (int t = chosen + 1; t < k; t++) {
                s[order.get(t)] += delta;
            }
            order.add(chosen + 1, j);
            end += delta;
        }

        Schedule schedule = new Schedule(inst, s);
        double makespan = mode == LastGapMode.ACTUAL ? schedule.makespan() : end;
        return new GreedyResult(schedule, makespan, List.of());
    }

    private static double actualMakespan(Instance inst, double[] s, List<Integer> order) {
        double m = 0;
        for (int job : order) {
            m = Math.max(m, s[job] + inst.p(job));
        }
        return m;
    }
}
