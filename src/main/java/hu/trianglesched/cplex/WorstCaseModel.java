package hu.trianglesched.cplex;

import hu.trianglesched.model.Instance;
import ilog.concert.IloException;
import ilog.concert.IloIntVar;
import ilog.concert.IloLinearNumExpr;
import ilog.concert.IloNumVar;
import ilog.cplex.IloCplex;

/**
 * Balogh et al. (2024) 3. fejezetének modellje: adott n-re olyan p_1 &gt;= ... &gt;= p_n inputot
 * keres, amelyen a Greedy és az optimum aránya maximális. A modell egyszerre szimulálja a Greedy
 * futását ((11)–(27) feltételek) és egy megengedett ütemezést, amely felülről becsüli az optimumot
 * ((4)–(10) feltételek, vagy helyettük az L_max alsó korlát, (28)).
 *
 * <h2>Eltérés a cikktől: a kvadratikus feltétel linearizálása</h2>
 * A cikk célfüggvénye max R az R · OPT &lt;= GR (1) feltétel mellett, P_n = 1 normálással (14).
 * Az (1) bilineáris, nemkonvex feltétel; a cikk SCIP-et használt, a CPLEX viszont nemkonvex
 * kvadratikus <em>feltételeket</em> nem kezel. Mivel minden más feltétel pozitívan homogén
 * (az input skálázásával minden folytonos változó ugyanúgy skálázódik), a P_n = 1 normálás
 * helyett rögzíthetjük az optimum felső becslését: OPT = C (alapértelmezés: C = 1). Ekkor
 * max R ⇔ max GR, és R* = GR* / C. Ez egyetlen MILP, azonos optimummal, és a big-M konstansok is
 * élesebbek (L = C, ill. 2C), mert minden méret, rés és kezdési idő a [0, C] intervallumba esik.
 *
 * <h2>Egyéb egyszerűsítés</h2>
 * A (3) rendezés miatt j &lt; i esetén min(P_i, P_j) = P_i, így a (4)–(7) linearizálás és a
 * PI_ij bináris változók elhagyhatók.
 *
 * <h2>Értelmezés</h2>
 * A modellben a Greedy makespanje a rések összege (2), és a maximális rések közül bármelyiket
 * választhatja (I_ij). Ez a {@link hu.trianglesched.greedy.LastGapMode#SUM_OF_GAPS} szemantika;
 * a valódi algoritmusban az így kapott értéket az egyenlő rések közötti választás epsilon-perturbációs
 * kikényszerítésével lehet (határértékben) elérni, ahogy a cikk 2. fejezete leírja.
 */
public final class WorstCaseModel {

    /** Az optimum becslésének módja. */
    public enum Bound {
        /** Megengedett ütemezés a modellben, (4)–(10): az arány GR / OPT. */
        EXACT_OPT,
        /** Az L_max alsó korlát, (28): az arány GR / L_max (2. táblázat). */
        LOWER_BOUND
    }

    private final CplexSettings settings;
    private final Bound bound;
    private final double scale;
    private boolean validInequalities = true;

    public WorstCaseModel(CplexSettings settings, Bound bound) {
        this(settings, bound, 1.0);
    }

    /**
     * @param scale az OPT-ra rögzített érték (C); a futás eredménye független tőle, csak a numerika
     *              függ tőle
     */
    public WorstCaseModel(CplexSettings settings, Bound bound, double scale) {
        this.settings = settings;
        this.bound = bound;
        this.scale = scale;
    }

    /**
     * Érvényes egyenlőtlenségek hozzáadása (alapértelmezés: be). Ezek az egészértékű modell
     * optimumát nem változtatják, csak az LP-relaxációt erősítik:
     * <ul>
     *   <li>EXACT_OPT esetén a (28) alsó korlát is (minden ütemezés makespanje &gt;= L_max),</li>
     *   <li>MG_i &lt;= MG_{i-1}: a legnagyobb rés sosem nő.</li>
     * </ul>
     * A cikk eredeti modelljének reprodukálásához kikapcsolható.
     */
    public WorstCaseModel validInequalities(boolean on) {
        this.validInequalities = on;
        return this;
    }

    public WorstCaseResult solve(int n) throws IloException {
        if (n < 2) {
            throw new IllegalArgumentException("n >= 2 szükséges.");
        }
        long t0 = System.nanoTime();
        IloCplex cplex = new IloCplex();
        try {
            settings.apply(cplex);
            Vars v = build(cplex, n);
            if (settings.exportPath() != null) {
                cplex.exportModel(settings.exportPath());
            }
            boolean found = cplex.solve();
            SolveStatus status = SolveStatus.of(cplex.getStatus(), found);
            if (!found) {
                return new WorstCaseResult(n, bound, status, Double.NaN, Double.NaN, null, null, seconds(t0));
            }
            double[] p = new double[n];
            for (int i = 1; i <= n; i++) {
                p[i - 1] = cplex.getValue(v.p[i]);
            }
            double gr = cplex.getValue(v.gr);
            double best = cplex.getBestObjValue();
            int[] chosen = new int[n]; // chosen[i]: az i. lépés után kettévágott rés indexe (1-től)
            chosen[1] = 1;
            for (int i = 2; i <= n - 1; i++) {
                for (int j = 1; j <= i - 1; j++) {
                    if (cplex.getValue(v.ind[i][j]) > 0.5) {
                        chosen[i] = j;
                    }
                }
            }
            Instance instance = toInstance(p);
            return new WorstCaseResult(n, bound, status, gr / scale, best / scale, instance, chosen, seconds(t0));
        } finally {
            cplex.end();
        }
    }

    /** A modell változói (1-től indexelve, a cikk jelölésével). */
    private static final class Vars {
        IloNumVar[] p;
        IloNumVar[][] g;
        IloIntVar[][] ind;
        IloNumVar[] mg;
        IloNumVar[] mv;
        IloIntVar[] mi;
        IloNumVar gr;
    }

    private Vars build(IloCplex cplex, int n) throws IloException {
        double c = scale;
        double lGap = c;       // big-M a rések feltételeiben (minden rés <= P_1 <= C)
        double lStart = 2 * c; // big-M a (8)-(9) diszjunkcióban
        Vars v = new Vars();

        // --- változók ---
        v.p = new IloNumVar[n + 1];
        for (int i = 1; i <= n; i++) {
            v.p[i] = cplex.numVar(0.0, c, "P_" + i);
        }
        v.g = new IloNumVar[n + 1][];
        for (int i = 1; i <= n; i++) {
            v.g[i] = new IloNumVar[i + 1];
            for (int j = 1; j <= i; j++) {
                v.g[i][j] = cplex.numVar(0.0, c, "G_" + i + "_" + j);
            }
        }
        v.ind = new IloIntVar[n][];
        for (int i = 2; i <= n - 1; i++) {
            v.ind[i] = new IloIntVar[i];
            for (int j = 1; j <= i - 1; j++) {
                v.ind[i][j] = cplex.boolVar("I_" + i + "_" + j);
            }
        }
        v.mg = new IloNumVar[n];
        v.mv = new IloNumVar[n];
        v.mi = new IloIntVar[n];
        for (int i = 1; i <= n - 1; i++) {
            v.mg[i] = cplex.numVar(0.0, c, "MG_" + i);
            v.mv[i] = cplex.numVar(0.0, c, "MV_" + i);
            v.mi[i] = cplex.boolVar("MI_" + i);
        }
        v.gr = cplex.numVar(0.0, n * c, "GR");

        // (2) GR = Σ_j G_nj
        IloLinearNumExpr sumLast = cplex.linearNumExpr();
        for (int j = 1; j <= n; j++) {
            sumLast.addTerm(1.0, v.g[n][j]);
        }
        sumLast.addTerm(-1.0, v.gr);
        cplex.addEq(sumLast, 0.0, "c2_makespan");

        // (3) P_i >= P_{i+1}
        for (int i = 1; i <= n - 1; i++) {
            cplex.addGe(lin(cplex, 1.0, v.p[i], -1.0, v.p[i + 1]), 0.0, "c3_sorted_" + i);
        }

        // (11), (13): G_11 = P_1, MG_1 = P_1   ((12): I_11 = 1 konstans)
        cplex.addEq(lin(cplex, 1.0, v.g[1][1], -1.0, v.p[1]), 0.0, "c11");
        cplex.addEq(lin(cplex, 1.0, v.mg[1], -1.0, v.p[1]), 0.0, "c13");

        // (15) MG_{n-1} <= 2 P_n : az utolsó munka növeli a makespant
        cplex.addLe(lin(cplex, 1.0, v.mg[n - 1], -2.0, v.p[n]), 0.0, "c15_last_increases");

        // (16)-(18) MG_i = max_j G_ij, I_ij jelöli a választott maximális rést
        for (int i = 2; i <= n - 1; i++) {
            IloLinearNumExpr one = cplex.linearNumExpr();
            for (int j = 1; j <= i - 1; j++) {
                cplex.addGe(lin(cplex, 1.0, v.mg[i], -1.0, v.g[i][j]), 0.0, "c16_" + i + "_" + j);
                // MG_i - L(1 - I_ij) <= G_ij
                IloLinearNumExpr e = lin(cplex, 1.0, v.mg[i], -1.0, v.g[i][j]);
                e.addTerm(lGap, v.ind[i][j]);
                cplex.addLe(e, lGap, "c17_" + i + "_" + j);
                one.addTerm(1.0, v.ind[i][j]);
            }
            cplex.addEq(one, 1.0, "c18_" + i);
        }

        // (19)-(22): a rések másolása, a választott rés helyére MV_{i-1} kerül
        for (int i = 2; i <= n; i++) {
            for (int j = 1; j <= i - 1; j++) {
                IloNumVar prev = v.g[i - 1][j];
                IloNumVar cur = v.g[i][j];
                if (i - 1 == 1) { // I_11 = 1
                    cplex.addEq(lin(cplex, 1.0, cur, -1.0, v.mv[1]), 0.0, "c21_22_" + i + "_" + j);
                } else if (j == i - 1) { // a G_{i-1,i-1} = P_{i-1} rés sosem a választott (I = 0)
                    cplex.addEq(lin(cplex, 1.0, cur, -1.0, prev), 0.0, "c19_20_" + i + "_" + j);
                } else {
                    IloIntVar ind = v.ind[i - 1][j];
                    // (19) G_{i-1,j} + L I >= G_ij
                    IloLinearNumExpr e19 = lin(cplex, 1.0, prev, -1.0, cur);
                    e19.addTerm(lGap, ind);
                    cplex.addGe(e19, 0.0, "c19_" + i + "_" + j);
                    // (20) G_{i-1,j} - L I <= G_ij
                    IloLinearNumExpr e20 = lin(cplex, 1.0, prev, -1.0, cur);
                    e20.addTerm(-lGap, ind);
                    cplex.addLe(e20, 0.0, "c20_" + i + "_" + j);
                    // (21) MV_{i-1} + L(1 - I) >= G_ij
                    IloLinearNumExpr e21 = lin(cplex, 1.0, v.mv[i - 1], -1.0, cur);
                    e21.addTerm(-lGap, ind);
                    cplex.addGe(e21, -lGap, "c21_" + i + "_" + j);
                    // (22) MV_{i-1} - L(1 - I) <= G_ij
                    IloLinearNumExpr e22 = lin(cplex, 1.0, v.mv[i - 1], -1.0, cur);
                    e22.addTerm(lGap, ind);
                    cplex.addLe(e22, lGap, "c22_" + i + "_" + j);
                }
            }
            // (27) G_ii = P_i : az új, P_i hosszú rés
            cplex.addEq(lin(cplex, 1.0, v.g[i][i], -1.0, v.p[i]), 0.0, "c27_" + i);
        }

        // (23)-(26): MV_i = max(P_{i+1}, MG_i - P_{i+1})
        for (int i = 1; i <= n - 1; i++) {
            cplex.addGe(lin(cplex, 1.0, v.mv[i], -1.0, v.p[i + 1]), 0.0, "c23_" + i);
            IloLinearNumExpr e24 = lin(cplex, 1.0, v.mv[i], -1.0, v.mg[i]);
            e24.addTerm(1.0, v.p[i + 1]);
            cplex.addGe(e24, 0.0, "c24_" + i);
            IloLinearNumExpr e25 = lin(cplex, 1.0, v.p[i + 1], -1.0, v.mv[i]);
            e25.addTerm(lGap, v.mi[i]);
            cplex.addGe(e25, 0.0, "c25_" + i);
            IloLinearNumExpr e26 = lin(cplex, 1.0, v.mg[i], -1.0, v.p[i + 1]);
            e26.addTerm(-1.0, v.mv[i]);
            e26.addTerm(-lGap, v.mi[i]);
            cplex.addGe(e26, -lGap, "c26_" + i);
        }

        if (bound == Bound.EXACT_OPT) {
            addScheduleConstraints(cplex, v, n, lStart);
        }
        if (bound == Bound.LOWER_BOUND || validInequalities) {
            addLowerBoundConstraints(cplex, v, n);
        }
        if (validInequalities) {
            for (int i = 2; i <= n - 1; i++) {
                cplex.addLe(lin(cplex, 1.0, v.mg[i], -1.0, v.mg[i - 1]), 0.0, "cut_mg_" + i);
            }
        }

        IloLinearNumExpr obj = cplex.linearNumExpr();
        obj.addTerm(1.0, v.gr);
        cplex.addMaximize(obj);
        return v;
    }

    /** (8)–(10): egy megengedett ütemezés, amelynek makespanje legfeljebb C (= OPT). */
    private void addScheduleConstraints(IloCplex cplex, Vars v, int n, double lStart) throws IloException {
        IloNumVar[] s = new IloNumVar[n + 1];
        for (int i = 1; i <= n; i++) {
            s[i] = cplex.numVar(0.0, scale, "S_" + i);
            // (10) S_i + P_i <= OPT = C
            cplex.addLe(lin(cplex, 1.0, s[i], 1.0, v.p[i]), scale, "c10_" + i);
        }
        for (int i = 2; i <= n; i++) {
            for (int j = 1; j <= i - 1; j++) {
                IloIntVar a = cplex.boolVar("A_" + i + "_" + j);
                // (8) S_i - S_j + L A_ij >= min(P_i, P_j) = P_i
                IloLinearNumExpr e8 = lin(cplex, 1.0, s[i], -1.0, s[j]);
                e8.addTerm(lStart, a);
                e8.addTerm(-1.0, v.p[i]);
                cplex.addGe(e8, 0.0, "c8_" + i + "_" + j);
                // (9) S_j - S_i + L(1 - A_ij) >= P_i
                IloLinearNumExpr e9 = lin(cplex, 1.0, s[j], -1.0, s[i]);
                e9.addTerm(-lStart, a);
                e9.addTerm(-1.0, v.p[i]);
                cplex.addGe(e9, -lStart, "c9_" + i + "_" + j);
            }
        }
    }

    /**
     * (28): 2 S_k + m_k &lt;= C minden k prefixre, ahol S_k a legnagyobb k elem közül a floor(k/2)
     * legkisebb összege, m_k pedig páratlan k-ra a középső elem. P rendezett, így ez lineáris.
     */
    private void addLowerBoundConstraints(IloCplex cplex, Vars v, int n) throws IloException {
        for (int k = 1; k <= n; k++) {
            IloLinearNumExpr e = cplex.linearNumExpr();
            int half = k / 2;
            for (int pos = k - half + 1; pos <= k; pos++) {
                e.addTerm(2.0, v.p[pos]);
            }
            if (k % 2 == 1) {
                e.addTerm(1.0, v.p[(k + 1) / 2]);
            }
            cplex.addLe(e, scale, "c28_" + k);
        }
    }

    private static IloLinearNumExpr lin(IloCplex cplex, double a, IloNumVar x, double b, IloNumVar y)
            throws IloException {
        IloLinearNumExpr e = cplex.linearNumExpr();
        e.addTerm(a, x);
        e.addTerm(b, y);
        return e;
    }

    private static Instance toInstance(double[] p) {
        double[] q = p.clone();
        for (int i = 0; i < q.length; i++) {
            q[i] = Math.max(q[i], 1e-12); // numerikus nullák ellen
        }
        return new Instance(q);
    }

    private static double seconds(long t0) {
        return (System.nanoTime() - t0) / 1e9;
    }
}
