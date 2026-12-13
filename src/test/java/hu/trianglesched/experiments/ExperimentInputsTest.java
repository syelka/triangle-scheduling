package hu.trianglesched.experiments;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.exact.ConsecutiveIntegers;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperimentInputsTest {

    @Test
    void familiesAreReproducible() {
        for (InstanceFamily f : InstanceFamily.values()) {
            Instance a = f.generate(new Random(7), 50, 1000);
            Instance b = f.generate(new Random(7), 50, 1000);
            assertEquals(a, b, f.name());
            assertEquals(50, a.n());
        }
    }

    @Test
    void goodFamiliesAreSolvedOptimallyByGreedy() {
        Random rnd = new Random(3);
        GreedyScheduler greedy = new GreedyScheduler();
        for (int it = 0; it < 300; it++) {
            int n = 2 + rnd.nextInt(60);
            Instance narrow = InstanceFamily.NARROW.generate(rnd, n, 1000);
            assertTrue(narrow.binaryTreeRatio() <= 2.0);
            assertEquals(LowerBounds.durr(narrow), greedy.run(narrow).makespan(), narrow.toString());

            Instance consecutive = InstanceFamily.CONSECUTIVE.generate(rnd, n, 1000);
            int p = (int) consecutive.min();
            int q = (int) consecutive.max();
            assertEquals((double) ConsecutiveIntegers.optimum(p, q), greedy.run(consecutive).makespan());
        }
    }

    @Test
    void nestedSequencesHaveVerifiedOptimum() {
        for (NestedConstruction.Nested nested : NestedConstruction.allUpTo(4096)) {
            Instance inst = nested.instance();
            Schedule s = nested.optimalSchedule(inst);
            assertTrue(s.isFeasible(0), nested.label());
            assertEquals(nested.optimum(), s.makespan(), nested.label());
            assertEquals(LowerBounds.trivial(inst), s.makespan(), nested.label());
        }
        // a cikk 1024 elemű sorozata C∘C
        assertEquals("3072, 1152, 768*2, 160*12, 96*16, 36*32, 24*64, 5*384, 3*512",
                NestedConstruction.of("CC").instance().toString());
    }

    @Test
    void searchReturnsVerifiedInstances() {
        BadInstanceSearch.Found f = new BadInstanceSearch(11, 40, 300).search(6);
        BruteForceSolver.Result r = new BruteForceSolver().solve(f.instance());
        assertEquals(r.makespan(), f.optimum());
        assertEquals(new GreedyScheduler().run(f.instance()).makespan(), f.greedy());
        assertTrue(f.ratio() >= 1.0);
    }
}
