package hu.trianglesched.exact;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.greedy.GreedyResult;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.Arrays;

/**
 * Pontos megoldó kis inputokra (kb. n &lt;= 12, ismétlődő méretekkel több), CPLEX nélkül.
 * A CPLEX-modellek ellenőrzésére és a tesztekhez készült.
 *
 * <p>Alapötlet: rögzített időrendi sorrend mellett a legkorábbi kezdés optimális, mert minden
 * feltétel s_b &gt;= s_a + min(p_a, p_b) alakú (a sorrendben a előbb van, mint b), és a makespan a
 * kezdési időkben monoton. Így elég a méretek (multihalmaz-)permutációit végignézni, korlátozás
 * és szétválasztás módszerrel: a Greedy megoldásból indulunk, és levágjuk azokat az ágakat,
 * amelyek alsó korlátja nem jobb a legjobb ismert megoldásnál.
 */
public final class BruteForceSolver {

    /**
     * @param schedule  a legjobb talált ütemezés
     * @param makespan  annak makespanje
     * @param optimal   igaz, ha a keresés lefutott (a megoldás bizonyítottan optimális)
     * @param nodes     a bejárt keresési csúcsok száma
     */
    public record Result(Schedule schedule, double makespan, boolean optimal, long nodes) {
    }

    private final long nodeLimit;

    public BruteForceSolver() {
        this(200_000_000L);
    }

    public BruteForceSolver(long nodeLimit) {
        this.nodeLimit = nodeLimit;
    }

    public Result solve(Instance inst) {
        return new Search(inst, nodeLimit).run();
    }

    private static final class Search {
        final Instance inst;
        final double[] q;      // különböző méretek, csökkenő sorrendben
        final int[] remaining; // osztályonként a még be nem tett munkák száma
        final int[] firstJob;  // az osztály első munkájának indexe az Instance-ban
        final int n;
        final int k;
        final long nodeLimit;
        final double lowerBound;

        final int[] orderClass;  // aktuális sorrend (osztályindexek)
        final double[] orderStart;
        double best;
        int[] bestClass;
        double[] bestStart;
        long nodes;
        boolean aborted;

        Search(Instance inst, long nodeLimit) {
            this.inst = inst;
            this.n = inst.n();
            this.q = inst.distinctSizes();
            this.k = q.length;
            this.remaining = new int[k];
            this.firstJob = new int[k];
            this.nodeLimit = nodeLimit;
            int c = 0;
            for (int j = 0; j < n; j++) {
                if (inst.p(j) != q[c]) {
                    c++;
                }
                if (remaining[c] == 0) {
                    firstJob[c] = j;
                }
                remaining[c]++;
            }
            this.orderClass = new int[n];
            this.orderStart = new double[n];
            this.lowerBound = LowerBounds.prefixMax(inst);
        }

        Result run() {
            // kezdő felső korlát: a Greedy két döntetlen-kezeléssel
            Schedule incumbent = null;
            best = Double.POSITIVE_INFINITY;
            for (TieBreak tb : TieBreak.values()) {
                GreedyResult g = new GreedyScheduler(tb, LastGapMode.ACTUAL).run(inst);
                if (g.schedule().makespan() < best) {
                    best = g.schedule().makespan();
                    incumbent = g.schedule();
                }
            }
            if (best > lowerBound) {
                double[] lastStart = new double[k];
                Arrays.fill(lastStart, Double.NEGATIVE_INFINITY);
                dfs(0, lastStart, 0.0);
            }
            Schedule schedule = bestClass == null ? incumbent : toSchedule();
            return new Result(schedule, schedule.makespan(), !aborted, nodes);
        }

        /**
         * @param depth     a már elhelyezett munkák száma
         * @param lastStart osztályonként a legkésőbbi kezdési idő (a sorrendben az utolsó ilyen munka)
         * @param maxEnd    az eddigi legnagyobb befejezési idő
         */
        void dfs(int depth, double[] lastStart, double maxEnd) {
            if (aborted || best <= lowerBound) {
                return;
            }
            if (++nodes > nodeLimit) {
                aborted = true;
                return;
            }
            if (depth == n) {
                if (maxEnd < best) {
                    best = maxEnd;
                    bestClass = orderClass.clone();
                    bestStart = orderStart.clone();
                }
                return;
            }
            double sLast = depth == 0 ? 0.0 : orderStart[depth - 1];
            double pLast = depth == 0 ? 0.0 : q[orderClass[depth - 1]];
            int remCount = 0;
            int minClass = -1;
            for (int c = 0; c < k; c++) {
                if (remaining[c] > 0) {
                    remCount += remaining[c];
                    minClass = c;
                }
            }
            for (int c = 0; c < k; c++) {
                if (remaining[c] == 0) {
                    continue;
                }
                // legkorábbi kezdés: s = max_a (s_a + min(p_a, q_c))
                double s = 0.0;
                for (int a = 0; a < k; a++) {
                    if (lastStart[a] != Double.NEGATIVE_INFINITY) {
                        s = Math.max(s, lastStart[a] + Math.min(q[a], q[c]));
                    }
                }
                double end = Math.max(maxEnd, s + q[c]);
                // alsó korlát: a hátralévő munkák közötti rések legalább q_min hosszúak
                double qMin = q[minClass];
                double lb = end;
                if (remCount > 1) {
                    int afterCount = remCount - 1;
                    double qMinAfter = (c == minClass && remaining[c] == 1) ? qMinOfOthers(c) : qMin;
                    lb = Math.max(lb, s + Math.min(q[c], qMinAfter) + (afterCount - 1) * qMinAfter + qMinAfter);
                }
                if (depth > 0) {
                    lb = Math.max(lb, sLast + Math.min(pLast, q[c]) + q[c]);
                }
                if (lb >= best) {
                    continue;
                }
                double old = lastStart[c];
                lastStart[c] = s;
                remaining[c]--;
                orderClass[depth] = c;
                orderStart[depth] = s;
                dfs(depth + 1, lastStart, end);
                remaining[c]++;
                lastStart[c] = old;
                if (aborted) {
                    return;
                }
            }
        }

        double qMinOfOthers(int except) {
            double m = Double.POSITIVE_INFINITY;
            for (int c = 0; c < k; c++) {
                if (c != except && remaining[c] > 0) {
                    m = Math.min(m, q[c]);
                }
            }
            return m;
        }

        Schedule toSchedule() {
            double[] start = new double[n];
            int[] used = new int[k];
            for (int t = 0; t < n; t++) {
                int c = bestClass[t];
                start[firstJob[c] + used[c]++] = bestStart[t];
            }
            return new Schedule(inst, start);
        }
    }
}
