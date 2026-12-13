package hu.trianglesched.greedy;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * A Greedy algoritmus (Dürr et al. 2018) hatékony, O(n log n) idejű megvalósítása.
 *
 * <h2>Ötlet</h2>
 * A kezdési időket nem tároljuk közvetlenül: az ütemezést a munkák időrendi listájaként és a
 * közöttük lévő rések hosszaként ábrázoljuk. Egy munka kezdési ideje az előtte lévő rések
 * összege, ezért a "későbbi munkák eltolása" egyetlen rés megnövelésével elvégezhető.
 *
 * <p>A listát egy implicit kulcsú treap (kiegyensúlyozott bináris keresőfa pozíció szerinti
 * kulccsal) tárolja. Minden csúcs részfájában karbantartjuk:
 * <ul>
 *   <li>a rések összegét (ebből adódnak a kezdési idők),</li>
 *   <li>a maximális rést (a legnagyobb, ill. döntetlennél az első/utolsó rés megtalálásához),</li>
 *   <li>a részfán belüli legnagyobb befejezési időt (a valódi makespanhez).</li>
 * </ul>
 * Így egy lépés (legnagyobb rés keresése, kettévágása, új munka beszúrása) várhatóan O(log n),
 * és a cikkben szereplő 1 048 576 elemű sorozat is másodpercek alatt lefut.
 *
 * <p>Az eredmény bitre megegyezik a definíciót szó szerint követő {@link ReferenceGreedy}
 * eredményével (ezt a tesztek ellenőrzik).
 */
public final class GreedyScheduler {

    private final TieBreak tieBreak;
    private final LastGapMode mode;
    private final boolean recordTrace;

    /** Alapértelmezés: első maximális rés, valódi makespan (Dürr et al. definíciója). */
    public GreedyScheduler() {
        this(TieBreak.FIRST, LastGapMode.ACTUAL, false);
    }

    public GreedyScheduler(TieBreak tieBreak, LastGapMode mode) {
        this(tieBreak, mode, false);
    }

    public GreedyScheduler(TieBreak tieBreak, LastGapMode mode, boolean recordTrace) {
        this.tieBreak = tieBreak;
        this.mode = mode;
        this.recordTrace = recordTrace;
    }

    public TieBreak tieBreak() {
        return tieBreak;
    }

    public LastGapMode mode() {
        return mode;
    }

    public GreedyResult run(Instance inst) {
        int n = inst.n();
        Treap t = new Treap(n);
        List<GreedyResult.Step> trace = recordTrace ? new ArrayList<>() : List.of();

        // 1. munka: a 0 időpontban kezdődik, egyetlen p_1 hosszú rés (a makespanig)
        t.root = t.newNode(0, inst.p(0), 0.0);
        double lastGapSum = inst.p(0); // SUM_OF_GAPS módban az utolsó rés hossza

        for (int j = 1; j < n; j++) {
            double pj = inst.p(j);
            int lastRank = j - 1; // jelenleg j munka van a listában
            double before = currentMakespan(t, lastGapSum);
            double lastGap = mode == LastGapMode.SUM_OF_GAPS ? lastGapSum : t.maxEnd[t.root] - t.sum[t.root];
            double innerMax = t.maxGap[t.root]; // a nem-utolsó rések maximuma (az utolsó csúcs tárolt rése 0)

            boolean chooseLast = tieBreak == TieBreak.FIRST ? lastGap > innerMax : lastGap >= innerMax;
            int rank;
            double x;
            if (chooseLast) {
                rank = lastRank;
                x = lastGap;
            } else {
                rank = tieBreak == TieBreak.FIRST ? t.rankOfFirstMax() : t.rankOfLastMax();
                x = innerMax;
            }

            // A választott rés két részre válik: [s_i, s_j) hossza p_j, [s_j, következő) hossza
            // max(x - p_j, p_j). Ha 2 p_j > x, ez épp a későbbi munkák 2 p_j - x eltolása.
            int[] parts = t.split(t.root, rank);
            int left = parts[0];
            int[] rest = t.split(parts[1], 1);
            int chosenNode = rest[0];
            int right = rest[1];

            t.gap[chosenNode] = pj;
            t.pull(chosenNode);
            int newNode;
            if (chooseLast) {
                newNode = t.newNode(j, pj, 0.0); // az új munka lesz az utolsó
                lastGapSum = Math.max(x - pj, pj);
            } else {
                newNode = t.newNode(j, pj, Math.max(x - pj, pj));
            }
            t.root = t.merge(t.merge(left, chosenNode), t.merge(newNode, right));

            if (recordTrace) {
                double after = currentMakespan(t, lastGapSum);
                trace.add(new GreedyResult.Step(j, pj, rank, x, chooseLast, after - before, after));
            }
        }

        double[] start = t.startTimes(n);
        Schedule schedule = new Schedule(inst, start);
        double makespan = mode == LastGapMode.ACTUAL ? t.maxEnd[t.root] : t.sum[t.root] + lastGapSum;
        return new GreedyResult(schedule, makespan, trace);
    }

    private double currentMakespan(Treap t, double lastGapSum) {
        return mode == LastGapMode.ACTUAL ? t.maxEnd[t.root] : t.sum[t.root] + lastGapSum;
    }

    /**
     * Implicit kulcsú treap tömbökben tárolva (1M csúcsnál is kevés memória, nincs objektum-overhead).
     * A csúcs "rése" a saját kezdési idejétől a következő munka kezdési idejéig tart; az időben
     * utolsó csúcs tárolt rése 0 (az utolsó rést külön kezeljük).
     */
    private static final class Treap {
        final int[] left;
        final int[] right;
        final int[] size;
        final int[] prio;
        final int[] job;
        final double[] len;    // a munka mérete (p)
        final double[] gap;    // a munka utáni rés
        final double[] sum;    // a részfa réseinek összege
        final double[] maxGap; // a részfa legnagyobb rése
        final double[] maxEnd; // a részfán belüli legnagyobb (relatív kezdés + p)
        final SplittableRandom rnd = new SplittableRandom(20240531L); // determinisztikus
        int count;
        int root = -1;

        Treap(int capacity) {
            left = new int[capacity];
            right = new int[capacity];
            size = new int[capacity];
            prio = new int[capacity];
            job = new int[capacity];
            len = new double[capacity];
            gap = new double[capacity];
            sum = new double[capacity];
            maxGap = new double[capacity];
            maxEnd = new double[capacity];
        }

        int newNode(int jobIndex, double p, double g) {
            int v = count++;
            left[v] = -1;
            right[v] = -1;
            prio[v] = rnd.nextInt();
            job[v] = jobIndex;
            len[v] = p;
            gap[v] = g;
            pull(v);
            return v;
        }

        void pull(int v) {
            int l = left[v];
            int r = right[v];
            double sl = l < 0 ? 0.0 : sum[l];
            size[v] = 1 + (l < 0 ? 0 : size[l]) + (r < 0 ? 0 : size[r]);
            sum[v] = sl + gap[v] + (r < 0 ? 0.0 : sum[r]);
            double mg = gap[v];
            if (l >= 0 && maxGap[l] > mg) {
                mg = maxGap[l];
            }
            if (r >= 0 && maxGap[r] > mg) {
                mg = maxGap[r];
            }
            maxGap[v] = mg;
            double me = sl + len[v];
            if (l >= 0) {
                me = Math.max(me, maxEnd[l]);
            }
            if (r >= 0) {
                me = Math.max(me, sl + gap[v] + maxEnd[r]);
            }
            maxEnd[v] = me;
        }

        /** Az első k csúcs a bal, a többi a jobb részbe kerül. */
        int[] split(int v, int k) {
            if (v < 0) {
                return new int[]{-1, -1};
            }
            int ls = left[v] < 0 ? 0 : size[left[v]];
            if (k <= ls) {
                int[] res = split(left[v], k);
                left[v] = res[1];
                pull(v);
                return new int[]{res[0], v};
            } else {
                int[] res = split(right[v], k - ls - 1);
                right[v] = res[0];
                pull(v);
                return new int[]{v, res[1]};
            }
        }

        int merge(int a, int b) {
            if (a < 0) {
                return b;
            }
            if (b < 0) {
                return a;
            }
            if (prio[a] > prio[b]) {
                right[a] = merge(right[a], b);
                pull(a);
                return a;
            } else {
                left[b] = merge(a, left[b]);
                pull(b);
                return b;
            }
        }

        /** Az időben első maximális rés pozíciója. */
        int rankOfFirstMax() {
            double target = maxGap[root];
            int v = root;
            int rank = 0;
            while (true) {
                int l = left[v];
                if (l >= 0 && maxGap[l] == target) {
                    v = l;
                    continue;
                }
                int ls = l < 0 ? 0 : size[l];
                if (gap[v] == target) {
                    return rank + ls;
                }
                rank += ls + 1;
                v = right[v];
            }
        }

        /** Az időben utolsó maximális rés pozíciója (az utolsó csúcs tárolt 0 rését kivéve). */
        int rankOfLastMax() {
            double target = maxGap[root];
            int v = root;
            int rank = 0;
            while (true) {
                int l = left[v];
                int r = right[v];
                int ls = l < 0 ? 0 : size[l];
                if (r >= 0 && maxGap[r] == target) {
                    rank += ls + 1;
                    v = r;
                    continue;
                }
                if (gap[v] == target) {
                    return rank + ls;
                }
                v = l;
            }
        }

        /** Kezdési idők a munkák indexe szerint (in-order bejárás, prefix-összegekkel). */
        double[] startTimes(int n) {
            double[] start = new double[n];
            int[] stack = new int[count + 1];
            int sp = 0;
            int v = root;
            double time = 0;
            while (v >= 0 || sp > 0) {
                while (v >= 0) {
                    stack[sp++] = v;
                    v = left[v];
                }
                v = stack[--sp];
                start[job[v]] = time;
                time += gap[v];
                v = right[v];
            }
            return start;
        }
    }
}
