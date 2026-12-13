package hu.trianglesched.experiments;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.ReferenceGreedy;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * A dolgozat kísérletsorozata. Négy rész, mindegyik CSV-fájlokat ír a kimeneti mappába, és a
 * konzolra összesítő táblázatot nyomtat:
 *
 * <ol>
 *   <li>{@link #runSmall} – kis inputok: a Greedy összevetése a pontos optimummal
 *       ({@code small.csv}, {@code small_summary.csv});</li>
 *   <li>{@link #runNested}, {@link #runNoisy}, {@link #runSearch} – szélsőségesen rossz esetek
 *       ({@code nested.csv}, {@code noisy.csv}, {@code noisy_summary.csv}, {@code search.csv});</li>
 *   <li>{@link #runLong} – hosszú inputok: futási idő és az L_max alsó korláthoz mért arány
 *       ({@code long.csv}, {@code long_summary.csv});</li>
 *   <li>{@link #runModels} – a két MILP-modell összehasonlítása (méret, idő; {@code models.csv},
 *       {@code models_summary.csv}).</li>
 * </ol>
 *
 * <p>Minden véletlen input a {@link Config#seed} értékből származik, így a kísérlet megismételhető:
 * a makespanek, az optimumok és az arányok gépfüggetlenek, csak a futási idők térnek el.
 */
public final class ExperimentSuite {

    /** A kísérletek paraméterei (az alapértékek a dolgozatban használt beállítások). */
    public static final class Config {
        public Path outDir = Path.of("results");
        public long seed = 2026L;

        /** Kis inputok: n értékei, inputok száma családonként és n-enként, a méretek felső határa. */
        public int[] smallN = {4, 6, 8, 10, 12, 14};
        public int smallCount = 300;
        public int smallMaxSize = 30;
        /** A kis inputok vizsgált családjai (alapértelmezés: mind; a seed családonként független). */
        public InstanceFamily[] smallFamilies = InstanceFamily.values();

        /** Modell-összehasonlítás: n értékei és az inputok száma (csak a nem triviális inputok). */
        public int[] modelN = {6, 8, 10, 12};
        public int modelCount = 20;

        /** Beágyazott rossz esetek: legnagyobb elemszám. */
        public int nestedMaxN = 4096;

        /** Zajos beágyazott esetek: alapsorozatok, zajszintek, minták száma. */
        public String[] noisyLabels = {"C", "AC", "BC", "CC", "ACC"};
        public double[] noiseLevels = {0.0001, 0.001, 0.01, 0.03, 0.1, 0.3};
        public int noisyCount = 20;

        /** Keresett rossz esetek: n értékei, újraindítások, lépések, méretkorlát. */
        public int[] searchN = {6, 8, 10};
        public int searchRestarts = 20;
        public int searchIterations = 3000;
        public int searchMaxSize = 60;

        /** Hosszú inputok: n értékei és az inputok száma n-enként. */
        public int[] longN = {100, 1_000, 10_000, 100_000, 1_000_000};
        public int[] longCount = {50, 50, 20, 10, 5};
        /** Eddig az n-ig mérjük a definíciót követő, O(n^2) idejű Greedyt is. */
        public int referenceMaxN = 10_000;

        /** Gyors próbafutás: minden méret és darabszám lecsökkentve. */
        public Config quick() {
            smallN = new int[]{4, 6, 8};
            smallCount = 40;
            modelN = new int[]{6, 8};
            modelCount = 3;
            nestedMaxN = 256;
            noisyLabels = new String[]{"C", "AC"};
            noisyCount = 5;
            searchN = new int[]{6};
            searchRestarts = 3;
            searchIterations = 500;
            longN = new int[]{100, 1_000, 10_000};
            longCount = new int[]{10, 10, 5};
            referenceMaxN = 1_000;
            return this;
        }
    }

    private final Config cfg;
    private final PrintStream out;
    private final GreedyScheduler greedyFirst = new GreedyScheduler(TieBreak.FIRST, LastGapMode.ACTUAL);
    private final GreedyScheduler greedyLast = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL);
    private final GreedyScheduler greedyGapSum = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS);

    public ExperimentSuite(Config cfg, PrintStream out) {
        this.cfg = cfg;
        this.out = out;
    }

    // =========================================================================================
    // 1. Kis inputok: Greedy és pontos optimum
    // =========================================================================================

    /**
     * Minden családból és n-ből {@code smallCount} véletlen input. Ha a Greedy eléri az L_max alsó
     * korlátot, az optimum megoldó nélkül bizonyított; egyébként a megadott pontos megoldó fut.
     */
    public void runSmall(ExactSolver solver) throws Exception {
        warmUp();
        out.println();
        out.println("=== 1. Kis inputok: Greedy és pontos optimum (megoldó: " + solver.name() + ") ===");
        out.printf("%-16s %3s %5s | %8s %8s %8s | %7s %9s %9s | %7s | %9s %9s %9s%n", "család", "n", "db",
                "korlát", "megoldó", "nem biz.", "opt.%", "átl.arány", "max.arány", "utolsó≠", "Greedy µs",
                "megoldó s", "max s");

        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("small.csv"), List.of(
                "family", "n", "index", "instance", "greedy", "greedy_last", "greedy_gapsum", "lower_bound", "opt",
                "opt_bound", "status", "ratio", "binary_tree_ratio", "greedy_micros", "solver", "solver_seconds",
                "variables", "binaries", "constraints"));
             CsvWriter summary = new CsvWriter(cfg.outDir.resolve("small_summary.csv"), List.of(
                     "family", "n", "count", "certified_by_bound", "solved", "unproven", "greedy_optimal",
                     "greedy_optimal_percent", "mean_ratio", "max_ratio", "last_differs", "mean_greedy_micros",
                     "mean_solver_seconds", "max_solver_seconds", "mean_variables", "mean_constraints"))) {

            for (InstanceFamily family : cfg.smallFamilies) {
                for (int n : cfg.smallN) {
                    Random rnd = new Random(seedFor(1, family.ordinal(), n));
                    int byBound = 0;
                    int solved = 0;
                    int unproven = 0;
                    int greedyOptimal = 0;
                    int lastDiffers = 0;
                    Stat ratio = new Stat();
                    Stat micros = new Stat();
                    Stat solverSeconds = new Stat();
                    Stat vars = new Stat();
                    Stat cons = new Stat();

                    for (int i = 0; i < cfg.smallCount; i++) {
                        Instance inst = family.generate(rnd, n, cfg.smallMaxSize);
                        double greedy = greedyFirst.run(inst).makespan();
                        double micro = timeMicros(greedyFirst, inst, 5);
                        double last = greedyLast.run(inst).makespan();
                        double gapSum = greedyGapSum.run(inst).makespan();
                        double lb = LowerBounds.prefixMax(inst);
                        micros.add(micro);
                        if (last != greedy) {
                            lastDiffers++;
                        }

                        double opt;
                        double bound;
                        String status;
                        String solverName = "";
                        double seconds = Double.NaN;
                        int nVars = 0;
                        int nBin = 0;
                        int nCons = 0;
                        if (greedy <= lb) {
                            opt = greedy;
                            bound = lb;
                            status = "BOUND"; // az alsó korlát bizonyítja az optimalitást
                            byBound++;
                        } else {
                            ExactSolver.Result r = solver.solve(inst);
                            opt = Math.min(r.makespan(), greedy);
                            bound = r.bound();
                            seconds = r.seconds();
                            solverName = solver.name();
                            nVars = r.variables();
                            nBin = r.binaries();
                            nCons = r.constraints();
                            solverSeconds.add(seconds);
                            if (nVars > 0) {
                                vars.add(nVars);
                                cons.add(nCons);
                            }
                            if (r.proven()) {
                                status = "SOLVED";
                                solved++;
                            } else {
                                status = "UNPROVEN";
                                unproven++;
                            }
                        }
                        boolean proven = !status.equals("UNPROVEN");
                        if (proven) {
                            ratio.add(greedy / opt);
                            if (greedy <= opt) {
                                greedyOptimal++;
                            }
                        }
                        rows.write(List.of(family.name(), n, i, inst.toString(), greedy, last, gapSum, lb, opt, bound,
                                status, greedy / opt, inst.binaryTreeRatio(), micro, solverName, seconds, nVars, nBin,
                                nCons));
                    }

                    int provenCount = byBound + solved;
                    double optimalPercent = provenCount == 0 ? Double.NaN : 100.0 * greedyOptimal / provenCount;
                    out.printf("%-16s %3d %5d | %8d %8d %8d | %7.2f %9.5f %9.5f | %7d | %9.2f %9s %9s%n",
                            family.label(), n, cfg.smallCount, byBound, solved, unproven, optimalPercent, ratio.mean(),
                            ratio.max(), lastDiffers, micros.mean(), fmt(solverSeconds.mean(), 3),
                            fmt(solverSeconds.max(), 3));
                    summary.write(List.of(family.name(), n, cfg.smallCount, byBound, solved, unproven, greedyOptimal,
                            optimalPercent, ratio.mean(), ratio.max(), lastDiffers, micros.mean(),
                            solverSeconds.mean(), solverSeconds.max(), vars.mean(), cons.mean()));
                }
            }
        }
        out.println("Oszlopok: korlát = a Greedy eléri L_max-ot (megoldó nélkül bizonyított optimum); megoldó = a pontos");
        out.println("megoldó bizonyította az optimumot; nem biz. = időkorlát; opt.% = a Greedy optimális (a bizonyított");
        out.println("inputok között); utolsó≠ = az utolsó-rés szabály más makespant ad, mint az első-rés szabály.");
    }

    // =========================================================================================
    // 2. Szélsőségesen rossz esetek
    // =========================================================================================

    /** Az összes beágyazott sorozat n <= nestedMaxN-ig: pontosan ismert optimum, három Greedy-változat. */
    public void runNested() throws IOException {
        warmUp();
        out.println();
        out.println("=== 2/a. Beágyazott rossz esetek (az optimum a konstrukcióból ismert) ===");
        out.printf("%-6s %5s %8s %4s | %9s %9s %9s | %10s | %9s%n", "címke", "n", "OPT", "ell.", "első rés",
                "utolsó rés", "résösszeg", "eps-pert.", "Greedy ms");
        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("nested.csv"), List.of(
                "label", "n", "depth", "opt", "opt_verified", "greedy_first", "ratio_first", "greedy_last",
                "ratio_last", "greedy_gapsum", "ratio_gapsum", "eps_greedy", "eps_opt_upper", "eps_opt_lower",
                "eps_ratio", "greedy_millis"))) {
            for (NestedConstruction.Nested nested : NestedConstruction.allUpTo(cfg.nestedMaxN)) {
                Instance inst = nested.instance();
                Schedule optSchedule = nested.optimalSchedule(inst);
                double opt = optSchedule.makespan();
                // ellenőrzés: az explicit ütemezés megengedett, és eléri az n * p_min alsó korlátot
                boolean verified = optSchedule.isFeasible(0) && opt == nested.optimum()
                        && opt == LowerBounds.trivial(inst);
                double first = greedyFirst.run(inst).makespan();
                double last = greedyLast.run(inst).makespan();
                double gapSum = greedyGapSum.run(inst).makespan();
                double millis = timeMicros(greedyFirst, inst, 5) / 1000.0;

                // a cikk epsilon-perturbációja: minden méret 1000-szeres, a négy legnagyobb +4, +1, +1, +0
                Instance pert = inst.perturbed(1000, 4, 1, 1, 0);
                double pertGreedy = greedyFirst.run(pert).makespan();
                Schedule pertSchedule = nested.optimalSchedule(pert);
                double pertUpper = pertSchedule.isFeasible(0) ? pertSchedule.makespan() : Double.NaN;
                double pertLower = Math.max(LowerBounds.trivial(pert), LowerBounds.prefixMax(pert));
                double pertRatio = pertGreedy / pertUpper; // alsó becslés az arányra (OPT <= pertUpper)

                out.printf("%-6s %5d %8s %4s | %9.5f %9.5f %9.5f | %10.5f | %9.3f%n", nested.label(), nested.n(),
                        Instance.format(opt), verified ? "ok" : "HIBA", first / opt, last / opt, gapSum / opt,
                        pertRatio, millis);
                rows.write(List.of(nested.label(), nested.n(), nested.depth(), opt, verified, first, first / opt,
                        last, last / opt, gapSum, gapSum / opt, pertGreedy, pertUpper, pertLower, pertRatio, millis));
            }
        }
    }

    /**
     * Zajos beágyazott esetek: a beágyazott sorozat minden méretét 10000-rel szorozzuk, majd
     * egymástól függetlenül, egyenletesen véletlenszerűen legfeljebb ±delta arányban megváltoztatjuk.
     * Az optimum itt nem ismert pontosan, de két oldalról becsülhető: alulról L_max, felülről az
     * eredeti optimális sorrendhez tartozó ütemezés (és a Greedy) makespanje.
     */
    public void runNoisy() throws IOException {
        warmUp();
        out.println();
        out.println("=== 2/b. Zajos beágyazott esetek (véletlen rossz inputok) ===");
        out.printf("%-6s %5s %8s %4s | %12s %12s %12s%n", "címke", "n", "zaj", "db", "arány alsó", "arány felső",
                "max. felső");
        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("noisy.csv"), List.of(
                "label", "n", "noise", "index", "greedy", "opt_lower", "opt_upper", "ratio_lower", "ratio_upper"));
             CsvWriter summary = new CsvWriter(cfg.outDir.resolve("noisy_summary.csv"), List.of(
                     "label", "n", "noise", "count", "mean_ratio_lower", "mean_ratio_upper", "max_ratio_upper",
                     "min_ratio_lower"))) {
            for (int li = 0; li < cfg.noisyLabels.length; li++) {
                NestedConstruction.Nested nested = NestedConstruction.of(cfg.noisyLabels[li]);
                if (nested.n() > cfg.nestedMaxN) {
                    continue;
                }
                double[] seq = nested.timeSequence();
                for (int di = 0; di < cfg.noiseLevels.length; di++) {
                    double delta = cfg.noiseLevels[di];
                    Random rnd = new Random(seedFor(2, li, di));
                    Stat lower = new Stat();
                    Stat upper = new Stat();
                    for (int i = 0; i < cfg.noisyCount; i++) {
                        double[] noisy = new double[seq.length];
                        for (int t = 0; t < seq.length; t++) {
                            double factor = 1.0 + delta * (2.0 * rnd.nextDouble() - 1.0);
                            noisy[t] = Math.max(1.0, Math.rint(10_000.0 * seq[t] * factor));
                        }
                        Instance inst = new Instance(noisy);
                        double greedy = greedyFirst.run(inst).makespan();
                        double optLower = LowerBounds.prefixMax(inst);
                        Schedule planted = Schedule.earliestStarts(inst, orderOf(noisy));
                        double optUpper = Math.min(greedy, planted.makespan());
                        lower.add(greedy / optUpper);
                        upper.add(greedy / optLower);
                        rows.write(List.of(nested.label(), nested.n(), delta, i, greedy, optLower, optUpper,
                                greedy / optUpper, greedy / optLower));
                    }
                    out.printf("%-6s %5d %7.2f%% %4d | %12.5f %12.5f %12.5f%n", nested.label(), nested.n(),
                            100 * delta, cfg.noisyCount, lower.mean(), upper.mean(), upper.max());
                    summary.write(List.of(nested.label(), nested.n(), delta, cfg.noisyCount, lower.mean(),
                            upper.mean(), upper.max(), lower.min()));
                }
            }
        }
        out.println("Az arány alsó becslése Greedy / (ismert megengedett ütemezés), a felső Greedy / L_max.");
    }

    /**
     * Az időrendi sorozat elemeinek megfeleltetése az {@link Instance} (méret szerint csökkenő)
     * indexeinek: az eredmény t. eleme annak a munkának az indexe, amely időrendben a t. helyen áll.
     */
    private static int[] orderOf(double[] timeSequence) {
        Integer[] byPosition = new Integer[timeSequence.length];
        for (int t = 0; t < byPosition.length; t++) {
            byPosition[t] = t;
        }
        // stabil rendezés méret szerint csökkenően: a k. legnagyobb elem pozíciója
        Arrays.sort(byPosition, (x, y) -> Double.compare(timeSequence[y], timeSequence[x]));
        int[] order = new int[timeSequence.length];
        for (int k = 0; k < byPosition.length; k++) {
            order[byPosition[k]] = k;
        }
        return order;
    }

    /** Rossz inputok keresése kis n-re; a talált inputok optimumát a megadott megoldó is ellenőrzi. */
    public void runSearch(ExactSolver verifier) throws Exception {
        out.println();
        out.println("=== 2/c. Keresett rossz esetek (hegymászó keresés, " + cfg.searchRestarts + " újraindítás) ===");
        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("search.csv"), List.of(
                "n", "restart", "instance", "greedy", "opt", "ratio", "evaluations", "seconds", "verifier",
                "verifier_opt", "verified"))) {
            for (int n : cfg.searchN) {
                Stat ratio = new Stat();
                BadInstanceSearch.Found best = null;
                int mismatches = 0;
                long t0 = System.nanoTime();
                for (int r = 0; r < cfg.searchRestarts; r++) {
                    long start = System.nanoTime();
                    BadInstanceSearch search = new BadInstanceSearch(seedFor(3, n, r), cfg.searchMaxSize,
                            cfg.searchIterations);
                    BadInstanceSearch.Found found = search.search(n);
                    double seconds = (System.nanoTime() - start) / 1e9;
                    ratio.add(found.ratio());
                    if (best == null || found.ratio() > best.ratio()) {
                        best = found;
                    }
                    String verifierName = "";
                    double verifierOpt = Double.NaN;
                    boolean verified = true;
                    if (verifier != null) {
                        ExactSolver.Result vr = verifier.solve(found.instance());
                        verifierName = verifier.name();
                        verifierOpt = vr.makespan();
                        verified = vr.proven() && vr.makespan() == found.optimum();
                        if (!verified) {
                            mismatches++;
                        }
                    }
                    rows.write(List.of(n, r, found.instance().toString(), found.greedy(), found.optimum(),
                            found.ratio(), found.evaluations(), seconds, verifierName, verifierOpt, verified));
                }
                out.printf("n = %2d: legrosszabb arány %.5f (Greedy %s, OPT %s; input: %s); az újraindítások átlaga"
                                + " %.5f, minimuma %.5f; %.1f s%s%n", n, best.ratio(), Instance.format(best.greedy()),
                        Instance.format(best.optimum()), best.instance(), ratio.mean(), ratio.min(),
                        (System.nanoTime() - t0) / 1e9,
                        verifier == null ? "" : (mismatches == 0 ? "; ellenőrizve: " + verifier.name()
                                : "; FIGYELEM: " + mismatches + " eltérés az ellenőrző megoldóval"));
            }
        }
    }

    // =========================================================================================
    // 3. Hosszú inputok
    // =========================================================================================

    /** A hosszú inputok családjai: (család, méretkorlát). */
    private record LongFamily(String name, String label, InstanceFamily family, int maxSize) {
    }

    private static final List<LongFamily> LONG_FAMILIES = List.of(
            new LongFamily("UNIFORM_100", "egyenletes [1, 100]", InstanceFamily.UNIFORM, 100),
            new LongFamily("UNIFORM_1E6", "egyenletes [1, 10^6]", InstanceFamily.UNIFORM, 1_000_000),
            new LongFamily("LOG_UNIFORM_1E6", "log-egyenl. [1, 10^6]", InstanceFamily.LOG_UNIFORM, 1_000_000),
            new LongFamily("NARROW_1E6", "szűk [5·10^5, 10^6]", InstanceFamily.NARROW, 1_000_000),
            new LongFamily("CONSECUTIVE", "egymást követő", InstanceFamily.CONSECUTIVE, 1_000));

    /**
     * Hosszú véletlen inputok: itt a pontos optimum megoldóval nem számolható ki, ezért a Greedyt az
     * L_max alsó korláthoz mérjük. Ha a kettő egyenlő, a Greedy bizonyítottan optimális.
     */
    public void runLong() throws IOException {
        warmUp();
        out.println();
        out.println("=== 3. Hosszú inputok: Greedy az L_max alsó korláthoz mérve, futási idők ===");
        out.printf("%-22s %8s %4s | %8s %11s %11s | %7s | %11s %11s %11s%n", "család", "n", "db", "biz.opt.%",
                "átl.arány≤", "max.arány≤", "utolsó≠", "Greedy ms", "max ms", "def. ms");
        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("long.csv"), List.of(
                "family", "n", "index", "greedy", "greedy_last", "lower_bound", "ratio_upper", "certified_optimal",
                "greedy_millis", "reference_millis", "bound_millis"));
             CsvWriter summary = new CsvWriter(cfg.outDir.resolve("long_summary.csv"), List.of(
                     "family", "n", "count", "certified_optimal", "certified_percent", "mean_ratio_upper",
                     "max_ratio_upper", "last_differs", "mean_greedy_millis", "max_greedy_millis",
                     "mean_reference_millis", "mean_bound_millis"))) {
            for (int fi = 0; fi < LONG_FAMILIES.size(); fi++) {
                LongFamily lf = LONG_FAMILIES.get(fi);
                for (int ni = 0; ni < cfg.longN.length; ni++) {
                    int n = cfg.longN[ni];
                    int count = cfg.longCount[Math.min(ni, cfg.longCount.length - 1)];
                    Random rnd = new Random(seedFor(4, fi, n));
                    int certified = 0;
                    int lastDiffers = 0;
                    Stat ratio = new Stat();
                    Stat millis = new Stat();
                    Stat refMillis = new Stat();
                    Stat boundMillis = new Stat();
                    for (int i = 0; i < count; i++) {
                        Instance inst = lf.family().generate(rnd, n, lf.maxSize());
                        int reps = n <= 10_000 ? 5 : (n <= 100_000 ? 3 : 1);
                        double ms = timeMicros(greedyFirst, inst, reps) / 1000.0;
                        double greedy = greedyFirst.run(inst).makespan();
                        double last = greedyLast.run(inst).makespan();
                        long b0 = System.nanoTime();
                        double lb = LowerBounds.prefixMax(inst);
                        double bms = (System.nanoTime() - b0) / 1e6;
                        double ref = Double.NaN;
                        if (n <= cfg.referenceMaxN && i < 3) { // a lassú változatból elég néhány mérés
                            ReferenceGreedy reference = new ReferenceGreedy(TieBreak.FIRST, LastGapMode.ACTUAL);
                            long r0 = System.nanoTime();
                            double refMakespan = reference.run(inst).makespan();
                            ref = (System.nanoTime() - r0) / 1e6;
                            if (refMakespan != greedy) {
                                throw new IllegalStateException("A két Greedy-megvalósítás eredménye eltér: " + inst);
                            }
                            refMillis.add(ref);
                        }
                        boolean cert = greedy <= lb;
                        if (cert) {
                            certified++;
                        }
                        if (last != greedy) {
                            lastDiffers++;
                        }
                        ratio.add(greedy / lb);
                        millis.add(ms);
                        boundMillis.add(bms);
                        rows.write(List.of(lf.name(), n, i, greedy, last, lb, greedy / lb, cert, ms, ref, bms));
                    }
                    out.printf("%-22s %8d %4d | %8.1f %11.7f %11.7f | %7d | %11.3f %11.3f %11s%n", lf.label(), n,
                            count, 100.0 * certified / count, ratio.mean(), ratio.max(), lastDiffers, millis.mean(),
                            millis.max(), fmt(refMillis.mean(), 3));
                    summary.write(List.of(lf.name(), n, count, certified, 100.0 * certified / count, ratio.mean(),
                            ratio.max(), lastDiffers, millis.mean(), millis.max(), refMillis.mean(),
                            boundMillis.mean()));
                }
            }
        }
        out.println("Oszlopok: biz.opt.% = a Greedy eléri L_max-ot, tehát bizonyítottan optimális; arány≤ = Greedy / L_max");
        out.println("(felső becslés a valódi arányra); def. ms = a definíciót követő O(n^2) megvalósítás ideje.");
    }

    // =========================================================================================
    // 4. A két MILP-modell összehasonlítása
    // =========================================================================================

    /**
     * A két modell összehasonlítása olyan egyenletes véletlen inputokon, amelyeken a Greedy nem éri
     * el az L_max korlátot (a többin a megoldónak nincs érdemi dolga). Mindkét megoldó ugyanazokat az
     * inputokat kapja.
     */
    public void runModels(ExactSolver timeIndexed, ExactSolver disjunctive) throws Exception {
        out.println();
        out.println("=== 4. A két MILP-modell összehasonlítása (nem triviális egyenletes inputok) ===");
        out.printf("%3s %4s | %-18s %9s %9s %8s %9s %9s | %-18s %9s %9s %8s %9s %9s%n", "n", "db",
                "modell", "változó", "feltétel", "biz.", "átl. s", "max s",
                "modell", "változó", "feltétel", "biz.", "átl. s", "max s");
        try (CsvWriter rows = new CsvWriter(cfg.outDir.resolve("models.csv"), List.of(
                "n", "index", "instance", "greedy", "lower_bound", "solver", "opt", "proven", "seconds", "variables",
                "binaries", "constraints"));
             CsvWriter summary = new CsvWriter(cfg.outDir.resolve("models_summary.csv"), List.of(
                     "n", "count", "solver", "mean_variables", "mean_binaries", "mean_constraints", "proven",
                     "mean_seconds", "max_seconds"))) {
            ExactSolver[] solvers = {timeIndexed, disjunctive};
            for (int n : cfg.modelN) {
                Random rnd = new Random(seedFor(5, 0, n));
                List<Instance> hard = new ArrayList<>();
                for (int attempts = 0; hard.size() < cfg.modelCount && attempts < 100_000; attempts++) {
                    Instance inst = InstanceFamily.UNIFORM.generate(rnd, n, cfg.smallMaxSize);
                    if (greedyFirst.run(inst).makespan() > LowerBounds.prefixMax(inst)) {
                        hard.add(inst);
                    }
                }
                StringBuilder line = new StringBuilder(String.format("%3d %4d", n, hard.size()));
                double[][] optima = new double[solvers.length][hard.size()];
                boolean[][] provenFlags = new boolean[solvers.length][hard.size()];
                for (int s = 0; s < solvers.length; s++) {
                    Stat vars = new Stat();
                    Stat bins = new Stat();
                    Stat cons = new Stat();
                    Stat secs = new Stat();
                    int proven = 0;
                    for (int i = 0; i < hard.size(); i++) {
                        Instance inst = hard.get(i);
                        ExactSolver.Result r = solvers[s].solve(inst);
                        optima[s][i] = r.makespan();
                        provenFlags[s][i] = r.proven();
                        vars.add(r.variables());
                        bins.add(r.binaries());
                        cons.add(r.constraints());
                        secs.add(r.seconds());
                        if (r.proven()) {
                            proven++;
                        }
                        rows.write(List.of(n, i, inst.toString(), greedyFirst.run(inst).makespan(),
                                LowerBounds.prefixMax(inst), solvers[s].name(), r.makespan(), r.proven(), r.seconds(),
                                r.variables(), r.binaries(), r.constraints()));
                    }
                    line.append(String.format(" | %-18s %9.0f %9.0f %8s %9.3f %9.3f", solvers[s].name(), vars.mean(),
                            cons.mean(), proven + "/" + hard.size(), secs.mean(), secs.max()));
                    summary.write(List.of(n, hard.size(), solvers[s].name(), vars.mean(), bins.mean(), cons.mean(),
                            proven, secs.mean(), secs.max()));
                }
                out.println(line);
                for (int i = 0; i < hard.size(); i++) {
                    if (provenFlags[0][i] && provenFlags[1][i] && optima[0][i] != optima[1][i]) {
                        throw new IllegalStateException("A két modell eltérő optimumot adott: " + hard.get(i));
                    }
                }
            }
        }
    }

    // =========================================================================================
    // Segédeszközök
    // =========================================================================================

    /** Determinisztikus seed egy kísérlet egy cellájához. */
    private long seedFor(int experiment, int a, int b) {
        return cfg.seed * 1_000_003L + experiment * 100_003L + a * 1_009L + b;
    }

    private boolean warmedUp;

    /** A JIT-fordító bemelegítése, hogy az első mérések ne legyenek torzak. */
    private void warmUp() {
        if (warmedUp) {
            return;
        }
        Random rnd = new Random(12345);
        for (int i = 0; i < 300; i++) {
            Instance inst = InstanceFamily.UNIFORM.generate(rnd, 200 + rnd.nextInt(2000), 1000);
            greedyFirst.run(inst);
            greedyLast.run(inst);
            LowerBounds.prefixMax(inst);
            if (i < 30) {
                new ReferenceGreedy(TieBreak.FIRST, LastGapMode.ACTUAL).run(inst);
            }
        }
        for (int i = 0; i < 20_000; i++) {
            greedyFirst.run(InstanceFamily.UNIFORM.generate(rnd, 4 + rnd.nextInt(12), 30));
        }
        warmedUp = true;
    }

    /** Egy Greedy-futás ideje mikroszekundumban: {@code reps} ismétlésből a leggyorsabb. */
    private static double timeMicros(GreedyScheduler scheduler, Instance inst, int reps) {
        long best = Long.MAX_VALUE;
        for (int r = 0; r < reps; r++) {
            long t0 = System.nanoTime();
            scheduler.run(inst);
            best = Math.min(best, System.nanoTime() - t0);
        }
        return best / 1000.0;
    }

    private static String fmt(double v, int digits) {
        return Double.isNaN(v) ? "-" : String.format("%." + digits + "f", v);
    }

    /** Futó statisztika: darabszám, átlag, minimum, maximum. */
    private static final class Stat {
        private int count;
        private double sum;
        private double min = Double.POSITIVE_INFINITY;
        private double max = Double.NEGATIVE_INFINITY;

        void add(double v) {
            count++;
            sum += v;
            min = Math.min(min, v);
            max = Math.max(max, v);
        }

        double mean() {
            return count == 0 ? Double.NaN : sum / count;
        }

        double min() {
            return count == 0 ? Double.NaN : min;
        }

        double max() {
            return count == 0 ? Double.NaN : max;
        }
    }
}
