package hu.trianglesched.lowerbound;

import hu.trianglesched.experiments.CsvWriter;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * A Greedy közelítési arányára adható alsó korlátok vizsgálata nagy inputokon (a dolgozat 6.
 * fejezete). Négy rész, mindegyik CSV-fájlt ír:
 * <ol>
 *   <li>{@link #runPowers}: a tömör bázisok k-szoros beágyazása a résösszeg-modellben
 *       ({@code powers.csv});</li>
 *   <li>{@link #runWords}: az A–H bázisokból képzett beágyazási szavak adott elemszámig
 *       ({@code words.csv});</li>
 *   <li>{@link #runSearch}: új tömör bázisok keresése ({@code bases.csv});</li>
 *   <li>{@link #runVerify}: ellenőrzés a valódi algoritmussal explicit inputokon
 *       ({@code verify.csv}).</li>
 * </ol>
 * A kis n-re vonatkozó pontos keresést a {@code worst} parancs (Balogh et al. modellje) végzi.
 */
public final class LowerBoundStudy {

    /** A vizsgálat paraméterei. */
    public static final class Config {
        public Path outDir = Path.of("results-lb");
        public int maxPower = 60;
        public long wordMaxN = 17_000_000L;
        public int wordsReported = 25;
        public long seed = 2026L;
        public int searchDepth = 10;
        public int searchIterations = 30_000;
        public double searchTemperature = 0.0003;
        public int[] searchSizes = {32, 48, 64};
        public List<String> verifyWords = List.of("C", "CC", "CCC", "CCCC", "B", "BB", "BBB", "D", "DD", "DDD", "F", "FF",
                "FFF", "H", "HH", "CE", "CED", "CEDD", "ACCD", "CCCD", "AEEDD", "BEDDF");

        public Config quick() {
            maxPower = 10;
            wordMaxN = 40_000L;
            searchIterations = 500;
            searchSizes = new int[]{32};
            verifyWords = List.of("C", "CC", "D", "DD", "CCD");
            return this;
        }
    }

    /** A perturbációs minták: minden méret 1000-szeres, a legnagyobbakhoz rendre ezek adódnak. */
    public static final double[][] PERTURBATIONS = {
            {1, 0}, {4, 1, 1, 0}, {2, 1, 0}, {1, 1, 1, 0}, {3, 2, 1, 0}, {8, 4, 2, 1, 0}};

    /** E fölötti elemszámnál csak a lényeges futások készülnek el (memória és idő miatt). */
    private static final int HUGE = 5_000_000;

    private final Config cfg;
    private final PrintStream out;

    public LowerBoundStudy(Config cfg, PrintStream out) {
        this.cfg = cfg;
        this.out = out;
    }

    /** A résösszeg-modell aránya egy tömör multihalmazon (az optimum n · min). */
    public static double modelRatio(SizeMultiset s) {
        return CompressedGreedy.ratio(CompressedGreedy.gapSumMakespan(s), s.size().multiply(s.min()));
    }

    // ------------------------------------------------------------------------------------------

    public void runPowers(List<CompactBase> bases) throws IOException {
        out.println();
        out.println("=== 1. A bázisok k-szoros beágyazása a résösszeg-modellben ===");
        try (CsvWriter csv = new CsvWriter(cfg.outDir.resolve("powers.csv"),
                List.of("base", "m", "k", "n", "distinct_sizes", "model_ratio", "gap_to_4_3", "millis"))) {
            for (CompactBase b : bases) {
                SizeMultiset x = b.multiset();
                SizeMultiset y = x;
                StringBuilder line = new StringBuilder(String.format("%-3s (m = %2d):", b.name(), b.n()));
                for (int k = 1; k <= cfg.maxPower; k++) {
                    if (k > 1) {
                        y = y.nest(x);
                    }
                    long t0 = System.nanoTime();
                    double r = modelRatio(y);
                    csv.write(List.of(b.name(), b.n(), k, y.size().toString(), y.distinct(), r, 4.0 / 3.0 - r,
                            (System.nanoTime() - t0) / 1e6));
                    if (k <= 4 || k == 10 || k == 20 || k == cfg.maxPower) {
                        line.append(String.format(" k=%d: %.6f", k, r));
                    }
                }
                out.println(line);
            }
        }
    }

    private record Word(String word, long n, double ratio) {
    }

    /** Az összes szó a bázisokból, amelynek elemszáma legfeljebb wordMaxN; a legjobbakat írja ki. */
    public void runWords(List<CompactBase> bases) throws IOException {
        out.println();
        out.println("=== 2. Beágyazási szavak legfeljebb " + cfg.wordMaxN + " elemig ===");
        List<Word> all = new ArrayList<>();
        Deque<Object[]> queue = new ArrayDeque<>();
        for (CompactBase b : bases) {
            queue.add(new Object[]{b.name(), b.multiset(), (long) b.n()});
        }
        while (!queue.isEmpty()) {
            Object[] cur = queue.poll();
            SizeMultiset s = (SizeMultiset) cur[1];
            long n = (long) cur[2];
            all.add(new Word((String) cur[0], n, modelRatio(s)));
            for (CompactBase b : bases) {
                long nn = n * b.n();
                if (nn <= cfg.wordMaxN) {
                    queue.add(new Object[]{cur[0] + b.name(), s.nest(b.multiset()), nn});
                }
            }
        }
        all.sort((x, y) -> Double.compare(y.ratio(), x.ratio()));
        try (CsvWriter csv = new CsvWriter(cfg.outDir.resolve("words.csv"), List.of("rank", "word", "n", "model_ratio"))) {
            for (int i = 0; i < all.size(); i++) {
                Word w = all.get(i);
                csv.write(List.of(i + 1, w.word(), w.n(), w.ratio()));
            }
        }
        long prev = 0;
        for (long lim : new long[]{1_100L, 33_000L, 1_100_000L, 4_200_000L, 17_000_000L}) {
            final long lo = prev;
            all.stream().filter(w -> w.n() > lo && w.n() <= lim).findFirst().ifPresent(w ->
                    out.printf("  %9d < n <= %-9d legjobb: %-7s n = %-9d %.6f%n", lo, lim, w.word(), w.n(), w.ratio()));
            prev = lim;
        }
        out.println("  összesen " + all.size() + " szó; a legjobbak:");
        for (int i = 0; i < Math.min(cfg.wordsReported, all.size()); i++) {
            out.printf("    %-8s n = %-9d %.6f%n", all.get(i).word(), all.get(i).n(), all.get(i).ratio());
        }
    }

    /** Új bázisok keresése; a talált bázisokat adja vissza. */
    public List<CompactBase> runSearch(List<CompactBase> starts) throws IOException {
        out.println();
        out.println("=== 3. Új tömör bázisok keresése (célfüggvény: arány a " + cfg.searchDepth
                + "-szoros beágyazáson) ===");
        List<CompactBase> found = new ArrayList<>();
        try (CsvWriter csv = new CsvWriter(cfg.outDir.resolve("bases.csv"), List.of(
                "name", "m", "start", "start_objective", "objective", "steps", "seconds", "sequence"))) {
            int idx = 0;
            for (CompactBase start : starts) {
                idx++;
                long t0 = System.nanoTime();
                CompactBaseSearch search = new CompactBaseSearch(cfg.seed + idx, cfg.searchDepth, cfg.searchIterations,
                        cfg.searchTemperature);
                CompactBaseSearch.Result r = search.search("S" + idx, start);
                double startObj = CompactBaseSearch.objective(start.timeSequence(), cfg.searchDepth);
                double secs = (System.nanoTime() - t0) / 1e9;
                csv.write(List.of(r.base().name(), start.n(), start.name(), startObj, r.objective(), r.steps(), secs,
                        r.base().sequenceText()));
                out.printf("%s (m = %d, kezdet: %s): %.6f -> %.6f, %.0f s%n    %s%n", r.base().name(), start.n(),
                        start.name(), startObj, r.objective(), secs, r.base().sequenceText());
                found.add(r.base());
            }
        }
        return found;
    }

    /** Kezdőbázis: m hosszú, 3 egységű, 3, 5, 3, 5, … mintázatú tömör sorozat. */
    public static CompactBase alternating(String name, int m) {
        long[] s = new long[m];
        s[0] = 3L * m;
        for (int t = 1; t < m; t++) {
            s[t] = t % 2 == 1 ? 3 : 5;
        }
        return new CompactBase(name, s);
    }

    // ------------------------------------------------------------------------------------------

    /**
     * Ellenőrzés a valódi algoritmussal: a szó explicit inputján lefuttatja a definíció szerinti
     * Greedyt (perturbálatlanul és a perturbációs mintákkal), az optimumra pedig a konstrukció
     * legkorábbi kezdésű ütemezése ad felső korlátot. A {@code GR / felső korlát} hányados így a
     * valódi algoritmus közelítési arányának bizonyított alsó korlátja.
     */
    public void runVerify(List<String> words) throws IOException {
        out.println();
        out.println("=== 4. Ellenőrzés explicit inputokon, a valódi algoritmussal ===");
        try (CsvWriter csv = new CsvWriter(cfg.outDir.resolve("verify.csv"), List.of(
                "word", "n", "opt", "planted_checked", "model_ratio", "gapsum_ratio", "first_ratio", "last_ratio",
                "perturbation", "perturbed_greedy", "perturbed_upper", "proven_ratio", "seconds"))) {
            for (String word : words) {
                long t0 = System.nanoTime();
                long[] seq = KnownBases.wordSequence(word);
                boolean huge = seq.length > HUGE;
                Instance inst = CompactBase.instance(seq);
                double opt = (double) seq.length * Arrays.stream(seq).min().getAsLong();
                // a legkorábbi kezdésű ütemezés a konstrukció szerint megengedett; kisebb inputon ellenőrizzük is
                Schedule planted = CompactBase.plantedSchedule(inst, seq);
                if (planted.makespan() != opt || (!huge && !planted.isFeasible(0))) {
                    throw new IllegalStateException("A konstrukció ütemezése hibás: " + word);
                }
                planted = null;
                double model = modelRatio(KnownBases.wordMultiset(word));
                double gapSum = huge ? Double.NaN
                        : new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(inst).makespan() / opt;
                double first = new GreedyScheduler().run(inst).makespan() / opt;
                double last = huge ? Double.NaN
                        : new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(inst).makespan() / opt;
                double best = first;
                String bestPattern = "nincs";
                double bestG = first * opt;
                double bestUpper = opt;
                for (double[] pattern : huge ? new double[][]{PERTURBATIONS[0]} : PERTURBATIONS) {
                    Instance pert = inst.perturbed(1000, pattern);
                    double g = new GreedyScheduler().run(pert).makespan();
                    double upper = CompactBase.plantedSchedule(pert, seq).makespan();
                    if (g / upper > best) {
                        best = g / upper;
                        bestPattern = Arrays.toString(pattern);
                        bestG = g;
                        bestUpper = upper;
                    }
                }
                double secs = (System.nanoTime() - t0) / 1e9;
                csv.write(List.of(word, seq.length, opt, !huge, model, gapSum, first, last, bestPattern, bestG, bestUpper,
                        best, secs));
                out.printf("%-7s n = %-9d modell %.6f | Greedy: első %.6f%s | perturbált %.6f %s | %.0f s%n", word,
                        seq.length, model, first, huge ? "" : String.format(", utolsó %.6f", last), best, bestPattern, secs);
            }
        }
    }
}
