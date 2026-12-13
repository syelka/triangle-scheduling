package hu.trianglesched.cplex;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.greedy.GreedyResult;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;
import ilog.concert.IloException;
import ilog.concert.IloIntVar;
import ilog.concert.IloLinearNumExpr;
import ilog.concert.IloNumVar;
import ilog.cplex.IloCplex;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Egy adott TS-input optimális makespanjének kiszámítása CPLEX-szel.
 *
 * <p>Két modell közül lehet választani:
 * <ul>
 *   <li>{@link Formulation#DISJUNCTIVE}: Balogh et al. (2024) (4)–(10) feltételei (amelyek
 *       Hanzálek et al. (2016) ILP-jét követik) rögzített méretekre. Minden i &lt; j párra egy
 *       bináris változó dönti el a sorrendjüket ("big-M" diszjunkció). Valós méretekre is működik.</li>
 *   <li>{@link Formulation#TIME_INDEXED}: időindexelt modell egész méretekre. Kihasználja, hogy
 *       egész méreteknél van egész kezdési idejű optimális ütemezés, és hogy a feltétel ekvivalens
 *       ezzel: minden q méretre és minden q hosszú [t, t+q-1] időablakban legfeljebb egy olyan munka
 *       kezdődhet, amelynek mérete &gt;= q. Az LP-relaxációja jóval erősebb.</li>
 *   <li>{@link Formulation#AUTO}: egész méreteknél és nem túl hosszú időhorizontnál időindexelt,
 *       egyébként diszjunktív.</li>
 * </ul>
 *
 * <p>Felső korlátként és MIP startként a Greedy ütemezést, alsó korlátként L_max-ot
 * ({@link LowerBounds#prefixMax}) használjuk.
 */
public final class CplexOptimalSolver {

    public enum Formulation {
        AUTO,
        DISJUNCTIVE,
        TIME_INDEXED
    }

    /** AUTO módban eddig a (különböző méretek száma × időhorizont) méretig időindexelt a modell. */
    public static final long TIME_INDEXED_LIMIT = 500_000L;

    private final CplexSettings settings;
    private final Formulation formulation;
    private boolean skipIfGreedyMatchesBound = true;

    public CplexOptimalSolver(CplexSettings settings) {
        this(settings, Formulation.AUTO);
    }

    public CplexOptimalSolver(CplexSettings settings, Formulation formulation) {
        this.settings = settings;
        this.formulation = formulation;
    }

    /**
     * Ha igaz (alapértelmezés), és a Greedy megoldás eléri az L_max alsó korlátot, akkor a CPLEX-et
     * nem indítjuk el (az optimum bizonyított). Futási idők méréséhez érdemes kikapcsolni.
     */
    public CplexOptimalSolver skipIfGreedyMatchesBound(boolean skip) {
        this.skipIfGreedyMatchesBound = skip;
        return this;
    }

    public OptimumResult solve(Instance inst) throws IloException {
        long t0 = System.nanoTime();
        Schedule greedy = bestGreedySchedule(inst);
        double ub = greedy.makespan();
        double lb = LowerBounds.prefixMax(inst);
        Formulation f = resolve(inst, ub);

        if (skipIfGreedyMatchesBound && ub <= lb) {
            return new OptimumResult(inst, f, SolveStatus.OPTIMAL_BY_BOUND, ub, lb, greedy, seconds(t0), 0, 0, 0);
        }

        IloCplex cplex = new IloCplex();
        try {
            settings.apply(cplex);
            Model model = f == Formulation.TIME_INDEXED
                    ? new TimeIndexedModel(cplex, inst, lb, ub)
                    : new DisjunctiveModel(cplex, inst, lb, ub);
            if (settings.warmStart()) {
                model.addStart(greedy);
            }
            if (settings.exportPath() != null) {
                cplex.exportModel(settings.exportPath());
            }

            int variables = cplex.getNcols();
            int binaries = cplex.getNbinVars();
            int constraints = cplex.getNrows();

            boolean found = cplex.solve();
            SolveStatus status = SolveStatus.of(cplex.getStatus(), found);
            double bound = lb;
            if (found || status == SolveStatus.OPTIMAL) {
                bound = Math.max(lb, cplex.getBestObjValue());
            }
            if (inst.isIntegral()) {
                // Egész inputnál az optimum egész, így a korlát felfelé kerekíthető.
                bound = Math.ceil(bound - 1e-6);
            }

            Schedule best = greedy; // a Greedy megoldás mindig megengedett
            if (found) {
                Schedule fromCplex = Schedule.earliestStarts(inst, model.timeOrder());
                if (fromCplex.makespan() < best.makespan()) {
                    best = fromCplex;
                }
            }
            double makespan = best.makespan();
            if (status == SolveStatus.NO_SOLUTION || status == SolveStatus.FEASIBLE) {
                // A Greedy megoldás mindig van; ha eléri a korlátot, az optimum bizonyított.
                status = makespan <= bound + 1e-9 * Math.max(1.0, makespan)
                        ? SolveStatus.OPTIMAL : SolveStatus.FEASIBLE;
            }
            if (status == SolveStatus.OPTIMAL) {
                bound = makespan;
            }
            return new OptimumResult(inst, f, status, makespan, bound, best, seconds(t0), variables, binaries,
                    constraints);
        } finally {
            cplex.end();
        }
    }

    private Formulation resolve(Instance inst, double ub) {
        if (formulation != Formulation.AUTO) {
            if (formulation == Formulation.TIME_INDEXED && !inst.isIntegral()) {
                throw new IllegalArgumentException("Az időindexelt modell csak egész méretekre használható.");
            }
            return formulation;
        }
        boolean small = (long) inst.distinctSizes().length * (long) Math.ceil(ub) <= TIME_INDEXED_LIMIT;
        return inst.isIntegral() && small ? Formulation.TIME_INDEXED : Formulation.DISJUNCTIVE;
    }

    /** A két döntetlen-kezelés közül a jobb Greedy ütemezés (valódi makespan szerint). */
    static Schedule bestGreedySchedule(Instance inst) {
        Schedule best = null;
        for (TieBreak tb : TieBreak.values()) {
            GreedyResult r = new GreedyScheduler(tb, LastGapMode.ACTUAL).run(inst);
            if (best == null || r.schedule().makespan() < best.makespan()) {
                best = r.schedule();
            }
        }
        return best;
    }

    private static double seconds(long t0) {
        return (System.nanoTime() - t0) / 1e9;
    }

    // ------------------------------------------------------------------------------------------

    private interface Model {
        void addStart(Schedule schedule) throws IloException;

        /** A megoldás munkái időrendben (a CPLEX kezdési idői szerint rendezve). */
        int[] timeOrder() throws IloException;
    }

    /**
     * Diszjunktív (big-M) modell, Balogh et al. (2024) (4)–(10) alapján, rögzített méretekkel.
     *
     * <pre>
     *   min  Cmax
     *   Cmax &gt;= S_j + p_j                                  minden j-re          (10)
     *   S_j - S_i &gt;= p_j - M1_ij (1 - Y_ij)                i &lt; j (p_i &gt;= p_j)    (8)
     *   S_i - S_j &gt;= p_j - M2_ij Y_ij                                            (9)
     *   0 &lt;= S_j &lt;= UB - p_j,  Y_ij ∈ {0,1}
     * </pre>
     * Mivel a méretek csökkenő sorrendben vannak, min(p_i, p_j) = p_j, így a cikk (4)–(7)
     * linearizálására nincs szükség. A big-M értékek párokra szabottak: M1 = UB - p_i + p_j,
     * M2 = UB. Egyenlő méretű munkák felcserélhetők, ezért közöttük rögzítjük a sorrendet
     * (szimmetriatörés), ami sok bináris változót megtakarít.
     */
    private static final class DisjunctiveModel implements Model {
        private final IloCplex cplex;
        private final Instance inst;
        private final IloNumVar cmax;
        private final IloNumVar[] s;
        private final IloIntVar[][] y; // y[i][j], i < j; null, ha a sorrend rögzített

        DisjunctiveModel(IloCplex cplex, Instance inst, double lb, double ub) throws IloException {
            this.cplex = cplex;
            this.inst = inst;
            int n = inst.n();
            cmax = cplex.numVar(lb, ub, "Cmax");
            s = new IloNumVar[n];
            for (int j = 0; j < n; j++) {
                s[j] = cplex.numVar(0.0, ub - inst.p(j), "S_" + (j + 1));
                IloLinearNumExpr e = cplex.linearNumExpr();
                e.addTerm(1.0, cmax);
                e.addTerm(-1.0, s[j]);
                cplex.addGe(e, inst.p(j), "end_" + (j + 1));
            }
            y = new IloIntVar[n][n];
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    double pi = inst.p(i);
                    double m = inst.p(j); // min(p_i, p_j)
                    if (pi == m) {
                        // szimmetriatörés: azonos méretek között i megelőzi j-t
                        IloLinearNumExpr e = cplex.linearNumExpr();
                        e.addTerm(1.0, s[j]);
                        e.addTerm(-1.0, s[i]);
                        cplex.addGe(e, m, "sym_" + (i + 1) + "_" + (j + 1));
                        continue;
                    }
                    IloIntVar yij = cplex.boolVar("Y_" + (i + 1) + "_" + (j + 1));
                    y[i][j] = yij;
                    double m1 = ub - pi + m;
                    double m2 = ub;
                    // S_j - S_i - M1*Y >= m - M1   (Y = 1: i előbb van)
                    IloLinearNumExpr e1 = cplex.linearNumExpr();
                    e1.addTerm(1.0, s[j]);
                    e1.addTerm(-1.0, s[i]);
                    e1.addTerm(-m1, yij);
                    cplex.addGe(e1, m - m1, "before_" + (i + 1) + "_" + (j + 1));
                    // S_i - S_j + M2*Y >= m        (Y = 0: j előbb van)
                    IloLinearNumExpr e2 = cplex.linearNumExpr();
                    e2.addTerm(1.0, s[i]);
                    e2.addTerm(-1.0, s[j]);
                    e2.addTerm(m2, yij);
                    cplex.addGe(e2, m, "after_" + (i + 1) + "_" + (j + 1));
                }
            }
            IloLinearNumExpr obj = cplex.linearNumExpr();
            obj.addTerm(1.0, cmax);
            cplex.addMinimize(obj);
        }

        @Override
        public void addStart(Schedule sched) throws IloException {
            int n = inst.n();
            List<IloNumVar> vars = new ArrayList<>();
            List<Double> vals = new ArrayList<>();
            vars.add(cmax);
            vals.add(sched.makespan());
            for (int j = 0; j < n; j++) {
                vars.add(s[j]);
                vals.add(sched.start(j));
            }
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    if (y[i][j] != null) {
                        vars.add(y[i][j]);
                        vals.add(sched.start(i) < sched.start(j) ? 1.0 : 0.0);
                    }
                }
            }
            cplex.addMIPStart(vars.toArray(new IloNumVar[0]),
                    vals.stream().mapToDouble(Double::doubleValue).toArray());
        }

        @Override
        public int[] timeOrder() throws IloException {
            int n = inst.n();
            double[] start = new double[n];
            for (int j = 0; j < n; j++) {
                start[j] = cplex.getValue(s[j]);
            }
            return sortByStart(start);
        }
    }

    /**
     * Időindexelt modell egész méretekre. Jelölés: q_1 &gt; q_2 &gt; ... &gt; q_K a különböző méretek,
     * c_k a q_k méretű munkák száma, H = a Greedy makespanje (felső korlát).
     *
     * <pre>
     *   X_{k,t} = 1  ⇔  egy q_k méretű munka a t időpontban kezdődik   (t = 0..H-q_k)
     *   Σ_t X_{k,t} = c_k                                                minden k-ra
     *   N_{k,t} = Σ_{k' &lt;= k} Σ_{τ &lt;= t} X_{k',τ}   (a legalább q_k méretű, t-ig induló munkák)
     *   N_{k,t} - N_{k,t-q_k} &lt;= 1      minden k-ra és t-re   (ablakfeltétel)
     *   Cmax &gt;= (t + q_k) X_{k,t}
     * </pre>
     * Az ablakfeltétel azt mondja ki, hogy bármely q_k hosszú időablakban legfeljebb egy, legalább
     * q_k méretű munka indulhat; ez ekvivalens a |s_i - s_j| &gt;= min(p_i, p_j) feltétellel.
     * Az N kumulatív változók miatt a mátrix ritka marad (soronként k+3 nem nulla elem).
     */
    private static final class TimeIndexedModel implements Model {
        private final IloCplex cplex;
        private final Instance inst;
        private final double[] q;
        private final int[] count;
        private final int horizon;
        private final IloNumVar cmax;
        private final IloIntVar[][] x;

        TimeIndexedModel(IloCplex cplex, Instance inst, double lb, double ub) throws IloException {
            this.cplex = cplex;
            this.inst = inst;
            this.q = inst.distinctSizes();
            int k = q.length;
            this.count = new int[k];
            for (int j = 0, c = 0; j < inst.n(); j++) {
                while (inst.p(j) != q[c]) {
                    c++;
                }
                count[c]++;
            }
            this.horizon = (int) Math.round(ub);
            cmax = cplex.numVar(Math.ceil(lb - 1e-9), ub, "Cmax");

            x = new IloIntVar[k][];
            for (int c = 0; c < k; c++) {
                int len = horizon - (int) q[c] + 1; // t = 0..H-q_c
                x[c] = new IloIntVar[len];
                IloLinearNumExpr total = cplex.linearNumExpr();
                for (int t = 0; t < len; t++) {
                    x[c][t] = cplex.boolVar("X_" + fmt(q[c]) + "_" + t);
                    total.addTerm(1.0, x[c][t]);
                    // Cmax >= (t + q_c) X ; ha t + q_c <= lb, a feltétel felesleges
                    if (t + q[c] > lb) {
                        IloLinearNumExpr e = cplex.linearNumExpr();
                        e.addTerm(1.0, cmax);
                        e.addTerm(-(t + q[c]), x[c][t]);
                        cplex.addGe(e, 0.0, "end_" + fmt(q[c]) + "_" + t);
                    }
                }
                cplex.addEq(total, count[c], "count_" + fmt(q[c]));
            }

            // kumulatív számlálók és ablakfeltételek
            int largerOrEqual = 0;
            for (int c = 0; c < k; c++) {
                largerOrEqual += count[c];
                IloNumVar[] nVar = new IloNumVar[horizon];
                for (int t = 0; t < horizon; t++) {
                    nVar[t] = cplex.numVar(0.0, largerOrEqual, "N_" + fmt(q[c]) + "_" + t);
                    // N_{c,t} = N_{c,t-1} + Σ_{c' <= c} X_{c',t}
                    IloLinearNumExpr def = cplex.linearNumExpr();
                    def.addTerm(1.0, nVar[t]);
                    if (t > 0) {
                        def.addTerm(-1.0, nVar[t - 1]);
                    }
                    for (int c2 = 0; c2 <= c; c2++) {
                        if (t < x[c2].length) {
                            def.addTerm(-1.0, x[c2][t]);
                        }
                    }
                    cplex.addEq(def, 0.0, "cum_" + fmt(q[c]) + "_" + t);
                }
                int w = (int) q[c];
                for (int t = w - 1; t < horizon; t++) {
                    // a [t-w+1, t] ablakban induló, legalább q_c méretű munkák száma <= 1
                    IloLinearNumExpr win = cplex.linearNumExpr();
                    win.addTerm(1.0, nVar[t]);
                    if (t - w >= 0) {
                        win.addTerm(-1.0, nVar[t - w]);
                    }
                    cplex.addLe(win, 1.0, "win_" + fmt(q[c]) + "_" + t);
                }
            }

            IloLinearNumExpr obj = cplex.linearNumExpr();
            obj.addTerm(1.0, cmax);
            cplex.addMinimize(obj);
        }

        @Override
        public void addStart(Schedule sched) throws IloException {
            List<IloNumVar> vars = new ArrayList<>();
            List<Double> vals = new ArrayList<>();
            boolean[][] on = new boolean[q.length][];
            for (int c = 0; c < q.length; c++) {
                on[c] = new boolean[x[c].length];
            }
            for (int j = 0; j < inst.n(); j++) {
                int c = classOf(inst.p(j));
                int t = (int) Math.round(sched.start(j));
                if (t < 0 || t >= on[c].length) {
                    return; // a Greedy ütemezés nem fér a horizontba (nem fordulhat elő)
                }
                on[c][t] = true;
            }
            for (int c = 0; c < q.length; c++) {
                for (int t = 0; t < x[c].length; t++) {
                    vars.add(x[c][t]);
                    vals.add(on[c][t] ? 1.0 : 0.0);
                }
            }
            vars.add(cmax);
            vals.add(sched.makespan());
            cplex.addMIPStart(vars.toArray(new IloNumVar[0]),
                    vals.stream().mapToDouble(Double::doubleValue).toArray());
        }

        @Override
        public int[] timeOrder() throws IloException {
            double[] start = new double[inst.n()];
            int job = 0;
            for (int c = 0; c < q.length; c++) {
                double[] v = cplex.getValues(x[c]);
                for (int t = 0; t < v.length; t++) {
                    if (v[t] > 0.5) {
                        start[job++] = t; // az osztály munkái egymás után következnek
                    }
                }
            }
            if (job != inst.n()) {
                throw new IllegalStateException("A CPLEX-megoldásból nem olvasható ki minden munka kezdési ideje.");
            }
            return sortByStart(start);
        }

        private int classOf(double p) {
            for (int c = 0; c < q.length; c++) {
                if (q[c] == p) {
                    return c;
                }
            }
            throw new IllegalArgumentException("Ismeretlen méret: " + p);
        }
    }

    static int[] sortByStart(double[] start) {
        Integer[] idx = new Integer[start.length];
        for (int j = 0; j < idx.length; j++) {
            idx[j] = j;
        }
        Arrays.sort(idx, Comparator.comparingDouble((Integer j) -> start[j]).thenComparingInt(j -> j));
        int[] order = new int[idx.length];
        for (int j = 0; j < idx.length; j++) {
            order[j] = idx[j];
        }
        return order;
    }

    private static String fmt(double v) {
        return Instance.format(v).replace('.', '_');
    }
}
