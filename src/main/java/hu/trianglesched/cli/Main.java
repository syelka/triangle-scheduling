package hu.trianglesched.cli;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.cplex.CplexExactSolver;
import hu.trianglesched.cplex.CplexOptimalSolver;
import hu.trianglesched.cplex.CplexSettings;
import hu.trianglesched.cplex.CplexSupport;
import hu.trianglesched.cplex.OptimumResult;
import hu.trianglesched.cplex.SolveStatus;
import hu.trianglesched.cplex.WorstCaseModel;
import hu.trianglesched.cplex.WorstCaseResult;
import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.exact.ConsecutiveIntegers;
import hu.trianglesched.experiments.Comparison;
import hu.trianglesched.experiments.CsvWriter;
import hu.trianglesched.experiments.ExactSolver;
import hu.trianglesched.experiments.ExperimentSuite;
import hu.trianglesched.experiments.PaperInstances;
import hu.trianglesched.experiments.RandomInstances;
import hu.trianglesched.experiments.RecursiveConstruction;
import hu.trianglesched.greedy.GreedyResult;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.lowerbound.CompactBase;
import hu.trianglesched.lowerbound.KnownBases;
import hu.trianglesched.lowerbound.LowerBoundStudy;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;
import ilog.concert.IloException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Parancssori belépési pont. Futtatás: {@code java -Djava.library.path=<cplex/bin/...> -jar
 * triangle-scheduling.jar <parancs> [opciók]}; a parancsok listáját a {@code help} írja ki.
 */
public final class Main {

    private static final Set<String> FLAGS = Set.of("trace", "verbose", "cplex", "no-cuts", "no-skip", "quick",
            "no-warmstart", "help");

    private Main() {
    }

    public static void main(String[] argv) {
        Locale.setDefault(Locale.ROOT);
        if (argv.length == 0 || argv[0].equals("help") || argv[0].equals("--help")) {
            printHelp();
            return;
        }
        try {
            Args a = new Args(argv, 1, FLAGS);
            switch (argv[0]) {
                case "greedy" -> greedy(a);
                case "exact" -> exact(a);
                case "opt" -> opt(a);
                case "compare" -> compare(a);
                case "random" -> random(a);
                case "worst" -> worst(a);
                case "paper" -> paper(a);
                case "recursive" -> recursive(a);
                case "consecutive" -> consecutive(a);
                case "experiment" -> experiment(a);
                case "lowerbound" -> lowerbound(a);
                default -> {
                    System.err.println("Ismeretlen parancs: " + argv[0]);
                    printHelp();
                    System.exit(2);
                }
            }
        } catch (IllegalArgumentException e) {
            System.err.println("Hiba: " + e.getMessage());
            System.exit(2);
        } catch (IOException e) {
            System.err.println("I/O hiba: " + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            // Az IloException-t szándékosan nem nevezzük meg itt: így a CPLEX nélküli parancsok
            // akkor is futnak, ha a cplex.jar nincs az osztályútvonalon.
            System.err.println("Hiba (" + e.getClass().getSimpleName() + "): " + e.getMessage());
            System.exit(1);
        } catch (NoClassDefFoundError | UnsatisfiedLinkError e) {
            System.err.println(CplexSupport.problemDescription());
            System.exit(1);
        }
    }

    private static void printHelp() {
        System.out.println("""
                Háromszög-ütemezés: Greedy algoritmus és CPLEX-alapú optimum-vizsgálat

                Használat: java -Djava.library.path=<CPLEX>/cplex/bin/<platform> -jar triangle-scheduling.jar <parancs> [opciók]

                Parancsok CPLEX nélkül:
                  greedy       --jobs "8,3,2,2" [--tie first|last] [--mode actual|gapsum] [--trace]
                               [--perturb "1000:4,1,1,0"]       a Greedy futtatása egy inputon
                  exact        --jobs "..."                       pontos optimum korlátozás és szétválasztással (n <= ~12)
                  paper                                           a cikkek inputjainak reprodukálása (--cplex: OPT CPLEX-szel)
                  recursive    [--steps 0..2]                     Balogh et al. rekurzív konstrukciója (1024 / 1048576 elem)
                  consecutive  [--max 200]                        egymást követő egészek: Greedy vs. 3. tétel

                Parancsok CPLEX-szel:
                  opt          --jobs "..." [--formulation auto|disjunctive|time] [--export model.lp] [--no-skip]
                  compare      --jobs "..." | --file inputs.txt [--solver cplex|bruteforce] [--csv out.csv]
                  random       --n 10 [--n-to 14] --count 100 [--min 1] [--max 30] [--dist uniform|loguniform]
                               [--seed 1] [--solver cplex|bruteforce] [--csv out.csv]
                  worst        --n 6 [--to 9] [--bound opt|lb] [--no-cuts] [--export model.lp] [--csv out.csv]
                                                                  Balogh et al. legrosszabb-eset modellje

                A dolgozat kísérletsorozata:
                  experiment   [--suite all|small,extreme,long,models] [--out results] [--solver cplex|bruteforce]
                               [--seed 2026] [--count 300] [--time 60] [--quick]
                                                                  small:   kis véletlen inputok, Greedy vs. pontos optimum
                                                                  extreme: beágyazott, zajos és keresett rossz esetek
                                                                  long:    hosszú inputok (n = 100 ... 1 000 000), futási idők
                                                                  models:  a két MILP-modell mérete és ideje (csak CPLEX-szel)
                                                                  Az extreme és a long rész CPLEX nélkül is fut.
                  lowerbound   [--parts powers,words,verify,search] [--out results-lb] [--max-power 60]
                               [--word-max-n 17000000] [--verify "CCCC,AEEDD"] [--iterations 30000] [--quick]
                                                                  alsó korlát a közelítési arányra beágyazott tömör
                                                                  sorozatokkal (CPLEX nem kell; a kis n-re vonatkozó
                                                                  pontos keresés a worst parancs)

                Közös CPLEX-opciók: --time <mp> (alapért. 60), --threads <k>, --verbose, --no-warmstart

                Input formátum: "8,3,2,2" vagy "96,36,24*2,5*12,3*16" (méret*darabszám).
                Fájl (--file): soronként egy input, '#' után megjegyzés.
                """);
    }

    // ---------------------------------------------------------------- greedy, exact

    private static void greedy(Args a) {
        Instance inst = Instance.parse(a.require("jobs"));
        TieBreak tie = TieBreak.valueOf(a.get("tie", "first").toUpperCase());
        LastGapMode mode = parseMode(a.get("mode", "actual"));
        boolean trace = a.flag("trace");
        String perturb = a.get("perturb", null);
        a.checkAllUsed();
        if (perturb != null) {
            inst = applyPerturbation(inst, perturb);
        }

        GreedyResult r = new GreedyScheduler(tie, mode, trace).run(inst);
        Schedule s = r.schedule();
        System.out.println("Input:            " + inst + "   (n = " + inst.n() + ")");
        System.out.println("Bináris fa arány: " + fmt4(inst.binaryTreeRatio())
                + (inst.binaryTreeRatio() <= 2 ? "  (<= 2, így a Greedy optimális)" : ""));
        System.out.println("Változat:         " + tie + " / " + mode);
        System.out.println("Greedy makespan:  " + Instance.format(r.makespan())
                + (mode == LastGapMode.SUM_OF_GAPS ? "   (az ütemezés valódi makespanje: " + Instance.format(s.makespan()) + ")" : ""));
        double lb = LowerBounds.prefixMax(inst);
        System.out.println("L_max alsó korlát: " + Instance.format(lb) + "   arány <= " + fmt4(r.makespan() / lb));
        System.out.println("Megengedett:      " + (s.isFeasible(1e-9 * s.makespan()) ? "igen" : "NEM: " + s.firstViolation(0)));
        if (inst.n() <= 64) {
            System.out.println("Ütemezés (méret@kezdés): " + s.describe());
        }
        if (trace) {
            System.out.println();
            System.out.println("lépés  méret     rés helye  rés hossza  utolsó?  növekmény  makespan");
            for (GreedyResult.Step st : r.trace()) {
                System.out.printf("%5d  %-9s %9d  %-10s  %-7s  %-9s  %s%n", st.job() + 1, Instance.format(st.size()),
                        st.gapPosition() + 1, Instance.format(st.gapLength()), st.lastGap() ? "igen" : "",
                        Instance.format(st.increase()), Instance.format(st.makespanAfter()));
            }
        }
    }

    private static void exact(Args a) {
        Instance inst = Instance.parse(a.require("jobs"));
        long limit = a.getLong("node-limit", 200_000_000L);
        a.checkAllUsed();
        long t0 = System.nanoTime();
        BruteForceSolver.Result r = new BruteForceSolver(limit).solve(inst);
        double greedy = new GreedyScheduler().run(inst).makespan();
        System.out.println("Input:     " + inst + "   (n = " + inst.n() + ")");
        System.out.println("OPT:       " + Instance.format(r.makespan()) + (r.optimal() ? "  (bizonyítottan optimális)" : "  (csomópontlimit, nem bizonyított)"));
        System.out.println("Greedy:    " + Instance.format(greedy) + "   arány: " + fmt4(greedy / r.makespan()));
        System.out.println("Ütemezés:  " + r.schedule().describe());
        System.out.printf("Idő: %.3f s, %d csomópont%n", (System.nanoTime() - t0) / 1e9, r.nodes());
    }

    // ---------------------------------------------------------------- CPLEX: opt, compare, random

    private static CplexSettings settings(Args a) {
        return new CplexSettings()
                .timeLimit(a.getDouble("time", 60))
                .threads(a.getInt("threads", 0))
                .verbose(a.flag("verbose"))
                .warmStart(!a.flag("no-warmstart"))
                .exportPath(a.get("export", null));
    }

    private static CplexOptimalSolver.Formulation formulation(Args a) {
        String f = a.get("formulation", "auto").toLowerCase();
        return switch (f) {
            case "auto" -> CplexOptimalSolver.Formulation.AUTO;
            case "disjunctive", "disj" -> CplexOptimalSolver.Formulation.DISJUNCTIVE;
            case "time", "time-indexed" -> CplexOptimalSolver.Formulation.TIME_INDEXED;
            default -> throw new IllegalArgumentException("Ismeretlen modell: " + f);
        };
    }

    private static void requireCplex() {
        String problem = CplexSupport.problemDescription();
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
    }

    private static void opt(Args a) throws IloException {
        Instance inst = Instance.parse(a.require("jobs"));
        CplexSettings settings = settings(a);
        CplexOptimalSolver.Formulation f = formulation(a);
        boolean noSkip = a.flag("no-skip");
        a.checkAllUsed();
        requireCplex();

        OptimumResult r = new CplexOptimalSolver(settings, f).skipIfGreedyMatchesBound(!noSkip).solve(inst);
        double greedy = new GreedyScheduler().run(inst).makespan();
        System.out.println("Input:        " + inst + "   (n = " + inst.n() + ")");
        System.out.println("Modell:       " + r.formulation());
        System.out.println("Státusz:      " + r.status());
        boolean proven = r.status().isProvenOptimal();
        if (proven) {
            System.out.println("OPT:          " + Instance.format(r.makespan()));
            System.out.println("Greedy:       " + Instance.format(greedy) + "   arány: " + fmt4(greedy / r.makespan()));
        } else {
            System.out.println("Legjobb ismert: " + Instance.format(r.makespan()) + "   (nem bizonyított; OPT >= "
                    + Instance.format(r.bestBound()) + ", relatív rés: " + fmt4(r.relativeGap()) + ")");
            System.out.println("Greedy:       " + Instance.format(greedy) + "   arány: " + fmt4(greedy / r.makespan())
                    + " .. " + fmt4(greedy / r.bestBound()));
        }
        System.out.printf("Idő:          %.3f s%n", r.seconds());
        if (inst.n() <= 64) {
            System.out.println((proven ? "Opt. ütemezés: " : "Legjobb ütemezés: ") + r.schedule().describe());
        }
        if (settings.exportPath() != null && r.status() != SolveStatus.OPTIMAL_BY_BOUND) {
            System.out.println("A modell kiírva: " + settings.exportPath());
        }
    }

    private static void compare(Args a) throws IloException, IOException {
        List<Instance> inputs = new ArrayList<>();
        if (a.has("file")) {
            for (String line : Files.readAllLines(Path.of(a.get("file", null)), StandardCharsets.UTF_8)) {
                String l = line.replaceAll("#.*", "").trim();
                if (!l.isEmpty()) {
                    inputs.add(Instance.parse(l));
                }
            }
        } else {
            inputs.add(Instance.parse(a.require("jobs")));
        }
        Runner runner = new Runner(a);
        a.checkAllUsed();
        runner.run(inputs);
    }

    private static void random(Args a) throws IloException, IOException {
        int nFrom = a.getInt("n", 10);
        int nTo = a.getInt("n-to", nFrom);
        int count = a.getInt("count", 100);
        int min = a.getInt("min", 1);
        int max = a.getInt("max", 30);
        long seed = a.getLong("seed", 1);
        RandomInstances.Distribution dist = switch (a.get("dist", "uniform").toLowerCase()) {
            case "uniform" -> RandomInstances.Distribution.UNIFORM;
            case "loguniform", "log" -> RandomInstances.Distribution.LOG_UNIFORM;
            default -> throw new IllegalArgumentException("Ismeretlen eloszlás: " + a.get("dist", ""));
        };
        Runner runner = new Runner(a);
        a.checkAllUsed();
        RandomInstances gen = new RandomInstances(seed, dist, min, max);
        List<Instance> inputs = new ArrayList<>();
        for (int n = nFrom; n <= nTo; n++) {
            for (int i = 0; i < count; i++) {
                inputs.add(gen.next(n));
            }
        }
        runner.run(inputs);
    }

    /** Greedy vs. optimum összevetés több inputon, táblázatos kimenettel, CSV-vel és összesítéssel. */
    private static final class Runner {
        final boolean useCplex;
        final CplexOptimalSolver solver;
        final String csv;

        Runner(Args a) {
            String s = a.get("solver", "cplex").toLowerCase();
            useCplex = switch (s) {
                case "cplex" -> true;
                case "bruteforce", "bf" -> false;
                default -> throw new IllegalArgumentException("Ismeretlen megoldó: " + s);
            };
            CplexSettings settings = settings(a);
            CplexOptimalSolver.Formulation f = formulation(a);
            boolean noSkip = a.flag("no-skip");
            solver = useCplex ? new CplexOptimalSolver(settings, f).skipIfGreedyMatchesBound(!noSkip) : null;
            csv = a.get("csv", null);
        }

        void run(List<Instance> inputs) throws IloException, IOException {
            if (useCplex) {
                requireCplex();
            }
            CsvWriter out = csv == null ? null : new CsvWriter(Path.of(csv), Comparison.Row.CSV_HEADER);
            try {
                System.out.printf("%-4s %-10s %-10s %-10s %-10s %-17s %-8s %s%n",
                        "n", "Greedy", "OPT", "L_max", "arány", "státusz", "idő(s)", "input");
                int optimal = 0;
                int unproven = 0;
                double sumRatio = 0;
                Comparison.Row worst = null;
                for (Instance inst : inputs) {
                    Comparison.Row row = useCplex ? Comparison.withCplex(inst, solver) : Comparison.withBruteForce(inst);
                    if (out != null) {
                        out.write(row.csvValues());
                    }
                    System.out.printf("%-4d %-10s %-10s %-10s %-10s %-17s %-8.2f %s%n", inst.n(),
                            Instance.format(row.greedy()), Instance.format(row.opt()), Instance.format(row.lowerBound()),
                            fmt4(row.ratio()), row.status(), row.seconds(), shorten(inst.toString(), 60));
                    if (row.greedyOptimal()) {
                        optimal++;
                    }
                    if (!row.status().startsWith("OPTIMAL")) {
                        unproven++;
                    }
                    sumRatio += row.ratio();
                    if (worst == null || row.ratio() > worst.ratio()) {
                        worst = row;
                    }
                }
                int m = inputs.size();
                System.out.println();
                System.out.printf("Összesen %d input; a Greedy optimális: %d (%.1f%%); átlagos arány: %.5f%n",
                        m, optimal, 100.0 * optimal / m, sumRatio / m);
                if (worst != null) {
                    System.out.printf("Legrosszabb arány: %.5f  (Greedy %s, OPT %s)  input: %s%n", worst.ratio(),
                            Instance.format(worst.greedy()), Instance.format(worst.opt()), worst.instance());
                }
                if (unproven > 0) {
                    System.out.println("Figyelem: " + unproven + " inputnál az optimum nem bizonyított (időkorlát); "
                            + "ott az arány csak alsó becslés.");
                }
                if (csv != null) {
                    System.out.println("CSV: " + csv);
                }
            } finally {
                if (out != null) {
                    out.close();
                }
            }
        }
    }

    // ---------------------------------------------------------------- experiment

    private static void experiment(Args a) throws Exception {
        Set<String> suites = new HashSet<>(Arrays.asList(a.get("suite", "all").toLowerCase().split(",")));
        boolean all = suites.contains("all");
        for (String s : suites) {
            if (!Set.of("all", "small", "extreme", "long", "models").contains(s)) {
                throw new IllegalArgumentException("Ismeretlen kísérlet: " + s + " (all, small, extreme, long, models)");
            }
        }
        boolean useCplex = switch (a.get("solver", "cplex").toLowerCase()) {
            case "cplex" -> true;
            case "bruteforce", "bf" -> false;
            default -> throw new IllegalArgumentException("Ismeretlen megoldó: " + a.get("solver", ""));
        };
        ExperimentSuite.Config cfg = new ExperimentSuite.Config();
        cfg.outDir = Path.of(a.get("out", "results"));
        cfg.seed = a.getLong("seed", cfg.seed);
        if (a.flag("quick")) {
            cfg.quick();
        }
        cfg.smallCount = a.getInt("count", cfg.smallCount);
        double timeLimit = a.getDouble("time", 60);
        int threads = a.getInt("threads", 0);
        a.checkAllUsed();

        // A small és a models részhez kell pontos megoldó; az extreme rész csak ellenőrzésre használja.
        boolean needsExact = all || suites.contains("small") || suites.contains("models");
        boolean wantsVerifier = all || suites.contains("extreme");
        ExactSolver primary = null;
        ExactSolver disjunctive = null;
        if (useCplex) {
            if (needsExact) {
                requireCplex();
            }
            if (needsExact || (wantsVerifier && CplexSupport.isAvailable())) {
                ExactSolver[] solvers = cplexSolvers(timeLimit, threads);
                primary = solvers[0];
                disjunctive = solvers[1];
            }
        } else if (needsExact || wantsVerifier) {
            primary = ExactSolver.bruteForce(50_000_000L);
        }

        long t0 = System.nanoTime();
        System.out.println("Kísérletsorozat; kimenet: " + cfg.outDir.toAbsolutePath() + ", seed: " + cfg.seed
                + (primary == null ? "" : ", pontos megoldó: " + primary.name()
                + (useCplex ? " (időkorlát: " + Instance.format(timeLimit) + " s)" : "")));
        System.out.println("Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name") + " "
                + System.getProperty("os.arch") + ", " + Runtime.getRuntime().availableProcessors() + " processzormag, "
                + (Runtime.getRuntime().maxMemory() >> 20) + " MB heap");
        ExperimentSuite suite = new ExperimentSuite(cfg, System.out);
        if (all || suites.contains("small")) {
            suite.runSmall(primary);
        }
        if (all || suites.contains("extreme")) {
            suite.runNested();
            suite.runNoisy();
            suite.runSearch(primary);
        }
        if (all || suites.contains("long")) {
            suite.runLong();
        }
        if (all || suites.contains("models")) {
            if (useCplex) {
                suite.runModels(primary, disjunctive);
            } else {
                System.out.println();
                System.out.println("A modell-összehasonlítás (models) csak CPLEX-szel futtatható, ezért kimarad.");
            }
        }
        System.out.printf("%nKész: %.1f s. A CSV-fájlok helye: %s%n", (System.nanoTime() - t0) / 1e9,
                cfg.outDir.toAbsolutePath());
    }

    /** Külön metódusban, hogy a CPLEX-osztályok csak akkor töltődjenek be, ha valóban kellenek. */
    private static ExactSolver[] cplexSolvers(double timeLimit, int threads) {
        CplexSettings settings = new CplexSettings().timeLimit(timeLimit).threads(threads);
        return new ExactSolver[]{
                new CplexExactSolver(settings, CplexOptimalSolver.Formulation.TIME_INDEXED),
                new CplexExactSolver(settings, CplexOptimalSolver.Formulation.DISJUNCTIVE)};
    }

    // ---------------------------------------------------------------- lowerbound

    private static void lowerbound(Args a) throws Exception {
        Set<String> parts = new HashSet<>(Arrays.asList(a.get("parts", "powers,words,verify").toLowerCase().split(",")));
        LowerBoundStudy.Config cfg = new LowerBoundStudy.Config();
        if (a.flag("quick")) {
            cfg.quick();
        }
        cfg.outDir = Path.of(a.get("out", "results-lb"));
        cfg.seed = a.getLong("seed", cfg.seed);
        cfg.maxPower = a.getInt("max-power", cfg.maxPower);
        cfg.wordMaxN = a.getLong("word-max-n", cfg.wordMaxN);
        cfg.searchIterations = a.getInt("iterations", cfg.searchIterations);
        cfg.searchDepth = a.getInt("depth", cfg.searchDepth);
        if (a.has("verify")) {
            cfg.verifyWords = Arrays.asList(a.get("verify", "").toUpperCase().split(","));
        }
        a.checkAllUsed();

        List<CompactBase> bases = new ArrayList<>(KnownBases.all().values());
        LowerBoundStudy study = new LowerBoundStudy(cfg, System.out);
        long t0 = System.nanoTime();
        System.out.println("Bázisok:");
        for (CompactBase b : bases) {
            System.out.printf("  %s (m = %d): %s%n", b.name(), b.n(), b.sequenceText());
        }
        if (parts.contains("search")) {
            List<CompactBase> starts = new ArrayList<>(List.of(CompactBase.c(), CompactBase.b()));
            for (int m : cfg.searchSizes) {
                starts.add(LowerBoundStudy.alternating("alt" + m, m));
            }
            study.runSearch(starts);
        }
        if (parts.contains("powers")) {
            study.runPowers(bases);
        }
        if (parts.contains("words")) {
            study.runWords(bases);
        }
        if (parts.contains("verify")) {
            study.runVerify(cfg.verifyWords);
        }
        System.out.printf("%nKész: %.1f s. A CSV-fájlok helye: %s%n", (System.nanoTime() - t0) / 1e9,
                cfg.outDir.toAbsolutePath());
    }

    // ---------------------------------------------------------------- CPLEX: worst

    private static void worst(Args a) throws IloException, IOException {
        int nFrom = a.getInt("n", 6);
        int nTo = a.getInt("to", nFrom);
        WorstCaseModel.Bound bound = switch (a.get("bound", "opt").toLowerCase()) {
            case "opt" -> WorstCaseModel.Bound.EXACT_OPT;
            case "lb" -> WorstCaseModel.Bound.LOWER_BOUND;
            default -> throw new IllegalArgumentException("--bound értéke opt vagy lb lehet.");
        };
        boolean cuts = !a.flag("no-cuts");
        CplexSettings settings = settings(a);
        String csv = a.get("csv", null);
        a.checkAllUsed();
        requireCplex();

        List<String> header = List.of("n", "bound", "status", "ratio", "ratio_upper_bound", "seconds", "instance_raw",
                "instance_integer", "greedy_gapsum", "greedy_first", "greedy_last", "opt", "lower_bound");
        // az ellenőrző optimum-számításhoz külön beállítás (a modell-export ott ne fusson)
        CplexSettings verifySettings = new CplexSettings().timeLimit(settings.timeLimit()).threads(settings.threads());
        CsvWriter out = csv == null ? null : new CsvWriter(Path.of(csv), header);
        try {
            for (int n = nFrom; n <= nTo; n++) {
                WorstCaseResult r = new WorstCaseModel(settings, bound).validInequalities(cuts).solve(n);
                System.out.printf("n = %d  [%s]  státusz: %s  R = %s  (felső korlát: %s)  %.1f s%n", n, bound,
                        r.status(), fmt5(r.ratio()), fmt5(r.ratioUpperBound()), r.seconds());
                if (r.instance() == null) {
                    if (out != null) {
                        out.write(List.of(n, bound, r.status(), "", "", r.seconds(), "", "", "", "", "", "", ""));
                    }
                    continue;
                }
                // Ellenőrzés: az input egész alakra hozása, és az értékek újraszámolása a modelltől függetlenül
                Optional<Instance> integral = r.instance().integerized(10_000, 1e-6);
                Instance check = integral.orElse(r.instance());
                double gapSum = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(check).makespan();
                double first = new GreedyScheduler(TieBreak.FIRST, LastGapMode.ACTUAL).run(check).makespan();
                double last = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(check).makespan();
                double lb = LowerBounds.prefixMax(check);
                double opt = check.n() <= 12 ? new BruteForceSolver().solve(check).makespan()
                        : new CplexOptimalSolver(verifySettings).solve(check).makespan();
                System.out.println("   input (modell):  " + r.instance());
                System.out.println("   input (egész):   " + (integral.isPresent() ? check : "nem sikerült egész alakra hozni"));
                System.out.printf("   ellenőrzés: Greedy résösszeg = %s, első rés = %s, utolsó rés = %s; OPT = %s, L_max = %s%n",
                        Instance.format(gapSum), Instance.format(first), Instance.format(last), Instance.format(opt), Instance.format(lb));
                System.out.printf("   ellenőrzött arány: GR/OPT = %s, GR/L_max = %s%n", fmt5(gapSum / opt), fmt5(gapSum / lb));
                if (out != null) {
                    out.write(List.of(n, bound, r.status(), r.ratio(), r.ratioUpperBound(), r.seconds(),
                            r.instance().toString(), integral.map(Instance::toString).orElse(""), gapSum, first, last, opt, lb));
                }
            }
        } finally {
            if (out != null) {
                out.close();
            }
        }
    }

    // ---------------------------------------------------------------- paper, recursive, consecutive

    private static void paper(Args a) throws IloException {
        boolean cplex = a.flag("cplex");
        CplexSettings settings = settings(a);
        a.checkAllUsed();
        if (cplex) {
            requireCplex();
        }
        System.out.println("A Greedy-oszlopok: első = Dürr-féle definíció (első maximális rés), utolsó = utolsó maximális rés,");
        System.out.println("résösszeg = Balogh et al. modellje (döntetlentől független), eps = (4,1,1,0)·1000 perturbáció, első rés.");
        System.out.println();
        System.out.printf("%-22s %-4s %-7s %-7s | %-6s %-6s %-9s %-8s | %-6s %-11s %-4s%n", "forrás", "n", "publ.GR",
                "publ.OPT", "első", "utolsó", "résösszeg", "eps/1000", "OPT", "OPT forrása", "OK?");
        int ok = 0;
        List<PaperInstances.Entry> entries = PaperInstances.all();
        for (PaperInstances.Entry e : entries) {
            Instance in = e.jobs();
            double first = new GreedyScheduler(TieBreak.FIRST, LastGapMode.ACTUAL).run(in).makespan();
            double last = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(in).makespan();
            double gapSum = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(in).makespan();
            double eps = new GreedyScheduler().run(in.perturbed(1000, 4, 1, 1, 0)).makespan() / 1000;
            double opt;
            String optSource;
            if (cplex) {
                OptimumResult r = new CplexOptimalSolver(settings).solve(in);
                opt = r.makespan();
                optSource = "CPLEX " + (r.status().isProvenOptimal() ? "opt" : "nem bizonyított");
            } else if (in.n() <= 16) {
                BruteForceSolver.Result r = new BruteForceSolver().solve(in);
                opt = r.makespan();
                optSource = r.optimal() ? "B&B" : "B&B limit";
            } else {
                Schedule s = RecursiveConstruction.optimalSchedule(in, in.n() == 32 ? 0 : 1);
                opt = s.makespan();
                optSource = s.makespan() <= LowerBounds.trivial(in) ? "konstr.=LB" : "konstr.";
            }
            boolean grMatch = e.publishedGreedy() == gapSum || e.publishedGreedy() == first || e.publishedGreedy() == last;
            boolean match = grMatch && opt == e.publishedOpt();
            if (match) {
                ok++;
            }
            System.out.printf("%-22s %-4d %-7s %-7s | %-6s %-6s %-9s %-8s | %-6s %-11s %-4s%n", e.source(), in.n(),
                    Instance.format(e.publishedGreedy()), Instance.format(e.publishedOpt()), Instance.format(first),
                    Instance.format(last), Instance.format(gapSum), Instance.format(Math.floor(eps * 1000) / 1000),
                    Instance.format(opt), optSource, match ? "igen" : "NEM");
        }
        System.out.println();
        System.out.println("Egyezés a publikált értékekkel: " + ok + " / " + entries.size());
        for (PaperInstances.Entry e : entries) {
            if (e.note().contains("elírás")) {
                System.out.println("Megjegyzés (" + e.jobs() + "): " + e.note());
            }
        }
        System.out.println("A rekurzív konstrukció 1 048 576 elemű lépéséhez: recursive --steps 2");
    }

    private static void recursive(Args a) {
        int steps = a.getInt("steps", 2);
        a.checkAllUsed();
        for (int k = 0; k <= steps; k++) {
            long t0 = System.nanoTime();
            Instance in = RecursiveConstruction.step(k);
            Schedule optSchedule = RecursiveConstruction.optimalSchedule(in, k);
            double lb = Math.max(LowerBounds.trivial(in), LowerBounds.prefixMax(in));
            boolean feasible = optSchedule.isFeasible(0);
            double first = new GreedyScheduler(TieBreak.FIRST, LastGapMode.ACTUAL).run(in).makespan();
            double last = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(in).makespan();

            Instance pe = in.perturbed(1000, 4, 1, 1, 0);
            double peGreedy = new GreedyScheduler().run(pe).makespan();
            Schedule peOpt = RecursiveConstruction.optimalSchedule(pe, k);
            double peLb = Math.max(LowerBounds.trivial(pe), LowerBounds.prefixMax(pe));

            System.out.printf("k = %d: n = %d%n", k, in.n());
            System.out.printf("   OPT = %s  (explicit ütemezés: %s, megengedett: %s; alsó korlát: %s; képlet: %s)%n",
                    Instance.format(optSchedule.makespan()), Instance.format(optSchedule.makespan()), feasible ? "igen" : "NEM",
                    Instance.format(lb), Instance.format(RecursiveConstruction.optimum(k)));
            System.out.printf("   Greedy, perturbálatlan: első rés = %s (%s), utolsó rés = %s (%s)%n",
                    Instance.format(first), fmt5(first / optSchedule.makespan()), Instance.format(last), fmt5(last / optSchedule.makespan()));
            System.out.printf("   Greedy, eps = (4,1,1,0)·1000: %s;  OPT in [%s, %s] (megengedett: %s)  =>  arány >= %s%n",
                    Instance.format(peGreedy), Instance.format(peLb), Instance.format(peOpt.makespan()),
                    peOpt.isFeasible(0) ? "igen" : "NEM", fmt6(peGreedy / peOpt.makespan()));
            System.out.printf("   (%.1f s)%n", (System.nanoTime() - t0) / 1e9);
        }
    }

    private static void consecutive(Args a) {
        int max = a.getInt("max", 200);
        a.checkAllUsed();
        long t0 = System.nanoTime();
        int checked = 0;
        int greedyMismatch = 0;
        int bfMismatch = 0;
        for (int q = 1; q <= max; q++) {
            for (int p = 1; p <= q; p++) {
                Instance in = ConsecutiveIntegers.instance(p, q);
                long formula = ConsecutiveIntegers.optimum(p, q);
                double g = new GreedyScheduler().run(in).makespan();
                checked++;
                if (g != formula) {
                    greedyMismatch++;
                    System.out.printf("ELTÉRÉS: p=%d q=%d Greedy=%s képlet=%d%n", p, q, Instance.format(g), formula);
                }
                if (q <= 11) {
                    double bf = new BruteForceSolver().solve(in).makespan();
                    if (bf != formula) {
                        bfMismatch++;
                        System.out.printf("ELTÉRÉS (B&B): p=%d q=%d OPT=%s képlet=%d%n", p, q, Instance.format(bf), formula);
                    }
                }
            }
        }
        System.out.printf("Ellenőrzött {p..q} inputok (q <= %d): %d; Greedy != 3. tétel: %d; B&B != 3. tétel (q <= 11): %d   (%.1f s)%n",
                max, checked, greedyMismatch, bfMismatch, (System.nanoTime() - t0) / 1e9);
        System.out.println("Példák: OPT(n) = ceil(n(n+1)/3):");
        for (int n : new int[]{5, 10, 15, 50, 100}) {
            System.out.printf("   n = %3d: OPT = %d, Greedy = %s%n", n, ConsecutiveIntegers.optimum(n),
                    Instance.format(new GreedyScheduler().run(ConsecutiveIntegers.instance(1, n)).makespan()));
        }
    }

    // ---------------------------------------------------------------- segédfüggvények

    private static LastGapMode parseMode(String s) {
        return switch (s.toLowerCase()) {
            case "actual" -> LastGapMode.ACTUAL;
            case "gapsum", "sum" -> LastGapMode.SUM_OF_GAPS;
            default -> throw new IllegalArgumentException("--mode értéke actual vagy gapsum lehet.");
        };
    }

    /** "1000:4,1,1,0" → szorzó 1000, eps = (4,1,1,0). */
    private static Instance applyPerturbation(Instance inst, String spec) {
        String[] parts = spec.split(":");
        double mult = Double.parseDouble(parts[0]);
        double[] eps = parts.length > 1
                ? Arrays.stream(parts[1].split(",")).mapToDouble(Double::parseDouble).toArray()
                : new double[0];
        return inst.perturbed(mult, eps);
    }

    private static String shorten(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    private static String fmt4(double v) {
        return String.format("%.4f", v);
    }

    private static String fmt5(double v) {
        return Double.isNaN(v) ? "-" : String.format("%.5f", v);
    }

    private static String fmt6(double v) {
        return String.format("%.6f", v);
    }
}
