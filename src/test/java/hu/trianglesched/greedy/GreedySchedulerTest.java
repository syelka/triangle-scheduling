package hu.trianglesched.greedy;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.exact.ConsecutiveIntegers;
import hu.trianglesched.experiments.RecursiveConstruction;
import hu.trianglesched.model.Instance;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GreedySchedulerTest {

    private static double greedy(Instance in, TieBreak tb, LastGapMode mode) {
        return new GreedyScheduler(tb, mode).run(in).makespan();
    }

    @Test
    void example8322DependsOnTieBreak() {
        Instance in = Instance.parse("8,3,2,2");
        // Dürr-féle definíció (első maximális rés): optimális, 8
        assertEquals(8.0, greedy(in, TieBreak.FIRST, LastGapMode.ACTUAL));
        // utolsó rés: 9 (Balogh et al. 2. ábra)
        assertEquals(9.0, greedy(in, TieBreak.LAST, LastGapMode.ACTUAL));
        // résösszeg-modell: döntetlentől független, 9
        assertEquals(9.0, greedy(in, TieBreak.FIRST, LastGapMode.SUM_OF_GAPS));
        assertEquals(9.0, greedy(in, TieBreak.LAST, LastGapMode.SUM_OF_GAPS));
        // epsilon-perturbációval a Dürr-féle Greedy is 9-et ad (Balogh et al. 4. fejezet)
        assertEquals(9002.0, greedy(in.perturbed(1000, 4, 1, 1, 0), TieBreak.FIRST, LastGapMode.ACTUAL));
    }

    @Test
    void schedulesMatchPaperFigures() {
        GreedyResult r = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(Instance.parse("8,3,2,2"));
        assertArrayEquals(new double[]{0, 3, 5, 7}, r.schedule().starts()); // Balogh et al. 2. ábra
    }

    @Test
    void durrLowerBoundExample() {
        // Dürr et al. 5. ábra: Greedy 42 (OPT 40)
        Instance in = Instance.parse("20,20,10,5,5,4,4,4,4");
        for (TieBreak tb : TieBreak.values()) {
            for (LastGapMode m : LastGapMode.values()) {
                assertEquals(42.0, greedy(in, tb, m));
            }
        }
    }

    @Test
    void recursiveConstructionValuesFromPaper() {
        double[] eps = {4, 1, 1, 0};
        assertEquals(114001.0, greedy(RecursiveConstruction.step(0).perturbed(1000, eps), TieBreak.FIRST, LastGapMode.ACTUAL));
        assertEquals(3814000.0, greedy(RecursiveConstruction.step(1).perturbed(1000, eps), TieBreak.FIRST, LastGapMode.ACTUAL));
        assertEquals(56001.0, greedy(Instance.parse("48,18,12,12,5*4,3*8").perturbed(1000, eps), TieBreak.FIRST, LastGapMode.ACTUAL));
    }

    @Test
    void millionElementInstance() {
        // Balogh et al.: 3 994 960 (perturbálatlan input, első rés)
        Instance t2 = RecursiveConstruction.step(2);
        GreedyResult r = new GreedyScheduler().run(t2);
        assertEquals(3_994_960.0, r.makespan());
        assertTrue(r.schedule().isFeasible(0));
    }

    @Test
    void fastImplementationEqualsReference() {
        Random rnd = new Random(42);
        for (int it = 0; it < 3000; it++) {
            int n = 1 + rnd.nextInt(30);
            int max = 1 + rnd.nextInt(it % 3 == 0 ? 4 : 50); // sok döntetlen is legyen
            double[] p = new double[n];
            for (int i = 0; i < n; i++) {
                p[i] = 1 + rnd.nextInt(max);
            }
            Instance in = new Instance(p);
            for (TieBreak tb : TieBreak.values()) {
                for (LastGapMode m : LastGapMode.values()) {
                    GreedyResult fast = new GreedyScheduler(tb, m).run(in);
                    GreedyResult ref = new ReferenceGreedy(tb, m).run(in);
                    assertEquals(ref.makespan(), fast.makespan(), in + " " + tb + "/" + m);
                    assertTrue(Arrays.equals(ref.schedule().starts(), fast.schedule().starts()), in + " " + tb + "/" + m);
                    assertTrue(fast.schedule().isFeasible(0), in.toString());
                }
            }
        }
    }

    @Test
    void fastEqualsReferenceOn1024Elements() {
        Instance t1 = RecursiveConstruction.step(1);
        for (TieBreak tb : TieBreak.values()) {
            for (LastGapMode m : LastGapMode.values()) {
                assertEquals(new ReferenceGreedy(tb, m).run(t1).makespan(), new GreedyScheduler(tb, m).run(t1).makespan());
            }
        }
    }

    @Test
    void gapSumModelIsTieIndependentAndUpperBoundsActualMakespan() {
        Random rnd = new Random(7);
        for (int it = 0; it < 2000; it++) {
            int n = 1 + rnd.nextInt(25);
            double[] p = new double[n];
            for (int i = 0; i < n; i++) {
                p[i] = 1 + rnd.nextInt(1 + rnd.nextInt(20));
            }
            Instance in = new Instance(p);
            GreedyResult first = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(in);
            GreedyResult last = new GreedyScheduler(TieBreak.LAST, LastGapMode.SUM_OF_GAPS).run(in);
            assertEquals(first.makespan(), last.makespan(), in.toString());
            assertTrue(first.makespan() >= first.schedule().makespan(), in.toString());
        }
    }

    @Test
    void optimalWhenBinaryTreeRatioAtMostTwo() {
        // Dürr et al. 1. tétel: R(p) <= 2 esetén a Greedy eléri a 2S + m alsó korlátot
        Random rnd = new Random(3);
        int tested = 0;
        while (tested < 500) {
            int n = 1 + rnd.nextInt(40);
            double[] p = new double[n];
            for (int i = 0; i < n; i++) {
                p[i] = 50 + rnd.nextInt(51); // [50, 100]: az arány legfeljebb 2
            }
            Instance in = new Instance(p);
            if (in.binaryTreeRatio() > 2) {
                continue;
            }
            tested++;
            for (TieBreak tb : TieBreak.values()) {
                assertEquals(LowerBounds.durr(in), greedy(in, tb, LastGapMode.ACTUAL), in.toString());
            }
        }
    }

    @Test
    void optimalOnConsecutiveIntegers() {
        // Balogh et al. 4. és 6. állítás: a Greedy optimális a {p, ..., q} inputokon
        for (int q = 1; q <= 80; q++) {
            for (int p = 1; p <= q; p++) {
                assertEquals((double) ConsecutiveIntegers.optimum(p, q),
                        greedy(ConsecutiveIntegers.instance(p, q), TieBreak.FIRST, LastGapMode.ACTUAL), "p=" + p + " q=" + q);
            }
        }
    }

    @Test
    void traceRecordsEveryStep() {
        GreedyResult r = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL, true).run(Instance.parse("8,3,2,2"));
        assertEquals(3, r.trace().size());
        GreedyResult.Step last = r.trace().get(2);
        assertEquals(3.0, last.gapLength());
        assertTrue(last.lastGap());
        assertEquals(1.0, last.increase());
        assertEquals(9.0, last.makespanAfter());
    }
}
