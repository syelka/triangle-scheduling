package hu.trianglesched.exact;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.experiments.PaperInstances;
import hu.trianglesched.experiments.RecursiveConstruction;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExactSolversTest {

    @Test
    void bruteForceMatchesTheorem3() {
        for (int q = 1; q <= 10; q++) {
            for (int p = 1; p <= q; p++) {
                BruteForceSolver.Result r = new BruteForceSolver().solve(ConsecutiveIntegers.instance(p, q));
                assertTrue(r.optimal());
                assertTrue(r.schedule().isFeasible(0));
                assertEquals((double) ConsecutiveIntegers.optimum(p, q), r.makespan(), "p=" + p + " q=" + q);
            }
        }
    }

    @Test
    void theorem3SpecialCase() {
        for (int n = 1; n <= 200; n++) {
            assertEquals((long) Math.ceil(n * (n + 1) / 3.0), ConsecutiveIntegers.optimum(n));
        }
    }

    @Test
    void publishedOptimaUpTo16Jobs() {
        for (PaperInstances.Entry e : PaperInstances.all()) {
            if (e.jobs().n() <= 16) {
                BruteForceSolver.Result r = new BruteForceSolver().solve(e.jobs());
                assertTrue(r.optimal(), e.jobs().toString());
                assertEquals(e.publishedOpt(), r.makespan(), e.jobs().toString());
            }
        }
    }

    @Test
    void n9InstanceBeatsPublishedTable1Value() {
        // Balogh et al. 1. táblázat n = 9-re 11/10-et közöl optimumként; ez az input 10/9-et ad.
        Instance in = Instance.parse("36,10,10,6,6,6,3,3,3");
        BruteForceSolver.Result opt = new BruteForceSolver().solve(in);
        assertTrue(opt.optimal());
        assertEquals(36.0, opt.makespan());
        double gapSum = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(in).makespan();
        double last = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(in).makespan();
        assertEquals(40.0, gapSum);
        assertEquals(40.0, last);
        assertTrue(gapSum / opt.makespan() > 11.0 / 10.0);
    }

    @Test
    void lowerBoundsAreValid() {
        Random rnd = new Random(11);
        for (int it = 0; it < 300; it++) {
            int n = 1 + rnd.nextInt(8);
            double[] p = new double[n];
            for (int i = 0; i < n; i++) {
                p[i] = 1 + rnd.nextInt(20);
            }
            Instance in = new Instance(p);
            double opt = new BruteForceSolver().solve(in).makespan();
            assertTrue(LowerBounds.prefixMax(in) <= opt, in.toString());
            assertTrue(LowerBounds.durr(in) <= LowerBounds.prefixMax(in));
            assertTrue(LowerBounds.trivial(in) <= LowerBounds.prefixMax(in));
        }
    }

    @Test
    void lemma1Example() {
        // Balogh et al. 1. lemma: n darab 3-as és n+1 darab 1-es: 2S + m = 2n + 1
        for (int n = 1; n <= 20; n++) {
            Instance in = Instance.parse("3*" + n + ", 1*" + (n + 1));
            assertEquals(2.0 * n + 1, LowerBounds.durr(in));
        }
    }

    @Test
    void recursiveConstructionStructureAndOptimum() {
        Instance t1 = RecursiveConstruction.step(1);
        assertEquals(1024, t1.n());
        // 4. táblázat
        assertEquals("3072, 1152, 768*2, 160*12, 96*16, 36*32, 24*64, 5*384, 3*512", t1.toString());
        for (int k = 0; k <= 2; k++) {
            Instance in = RecursiveConstruction.step(k);
            Schedule s = RecursiveConstruction.optimalSchedule(in, k);
            assertTrue(s.isFeasible(0));
            assertEquals(RecursiveConstruction.optimum(k), s.makespan());
            assertEquals(LowerBounds.trivial(in), s.makespan()); // így bizonyítottan optimális
        }
        assertEquals(1_048_576, RecursiveConstruction.step(2).n());
    }
}
