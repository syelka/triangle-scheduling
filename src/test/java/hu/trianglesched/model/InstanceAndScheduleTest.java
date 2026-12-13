package hu.trianglesched.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstanceAndScheduleTest {

    @Test
    void parsesMultiplicitiesAndSortsDescending() {
        Instance in = Instance.parse("3*2, 96 24x2;5");
        assertArrayEquals(new double[]{96, 24, 24, 5, 3, 3}, in.sizes());
        assertEquals("96, 24*2, 5, 3*2", in.toString());
        assertTrue(in.isIntegral());
    }

    @Test
    void binaryTreeRatio() {
        // Dürr et al.: 8,3,2,2 -> max(8/3, 3/2, 3/2) = 8/3
        assertEquals(8.0 / 3.0, Instance.parse("8,3,2,2").binaryTreeRatio(), 1e-12);
        assertEquals(1.0, Instance.parse("5,5,5").binaryTreeRatio(), 1e-12);
    }

    @Test
    void perturbationKeepsOrder() {
        Instance in = Instance.parse("8,3,2,2").perturbed(1000, 4, 1, 1, 0);
        assertArrayEquals(new double[]{8004, 3001, 2001, 2000}, in.sizes());
    }

    @Test
    void integerizesSolverOutput() {
        Instance raw = new Instance(1.0, 0.3750000001, 0.25, 0.2499999999);
        assertEquals(Instance.parse("8,3,2,2"), raw.integerized(1000, 1e-6).orElseThrow());
    }

    @Test
    void feasibilityCheck() {
        Instance in = Instance.parse("8,3,2,2");
        assertTrue(new Schedule(in, new double[]{0, 4, 2, 6}).isFeasible(0)); // 1. ábra
        assertFalse(new Schedule(in, new double[]{0, 4, 2, 5}).isFeasible(0)); // |5-4| < 2
        assertFalse(new Schedule(in, new double[]{0, 2, 4, 6}).isFeasible(0)); // |2-0| < 3
        assertEquals(8.0, new Schedule(in, new double[]{0, 4, 2, 6}).makespan());
    }

    @Test
    void earliestStartsForGivenOrder() {
        Instance in = Instance.parse("8,3,2,2");
        // 8, 2, 3, 2 sorrend -> 0, 2, 4, 6 kezdések, makespan 8 (optimális)
        Schedule s = Schedule.earliestStarts(in, new int[]{0, 2, 1, 3});
        assertArrayEquals(new double[]{0, 4, 2, 6}, s.starts());
        assertEquals(8.0, s.makespan());
        assertTrue(s.isFeasible(0));
    }
}
