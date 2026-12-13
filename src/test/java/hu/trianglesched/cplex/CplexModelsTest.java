package hu.trianglesched.cplex;

import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.model.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A CPLEX-modellek tesztjei. Ha a CPLEX nem érhető el (nincs natív könyvtár), a tesztek
 * kimaradnak (skipped), nem buknak el.
 */
class CplexModelsTest {

    @BeforeEach
    void requireCplex() {
        assumeTrue(CplexSupport.isAvailable(), "A CPLEX nem érhető el: " + CplexSupport.problemDescription());
    }

    private static CplexSettings settings() {
        return new CplexSettings().timeLimit(60).threads(1);
    }

    @Test
    void optimumMatchesBruteForceForBothFormulations() throws Exception {
        Random rnd = new Random(5);
        for (int it = 0; it < 25; it++) {
            int n = 2 + rnd.nextInt(7);
            double[] p = new double[n];
            for (int i = 0; i < n; i++) {
                p[i] = 1 + rnd.nextInt(2 + rnd.nextInt(15));
            }
            Instance in = new Instance(p);
            double expected = new BruteForceSolver().solve(in).makespan();
            for (CplexOptimalSolver.Formulation f : new CplexOptimalSolver.Formulation[]{
                    CplexOptimalSolver.Formulation.DISJUNCTIVE, CplexOptimalSolver.Formulation.TIME_INDEXED}) {
                OptimumResult r = new CplexOptimalSolver(settings(), f).skipIfGreedyMatchesBound(false).solve(in);
                assertTrue(r.status().isProvenOptimal(), in + " " + f);
                assertEquals(expected, r.makespan(), in + " " + f);
                assertTrue(r.schedule().isFeasible(0), in + " " + f);
            }
        }
    }

    @Test
    void paperInstances() throws Exception {
        assertEquals(40.0, new CplexOptimalSolver(settings()).solve(Instance.parse("20,20,10,5,5,4,4,4,4")).makespan());
        assertEquals(48.0, new CplexOptimalSolver(settings()).solve(Instance.parse("48,18,12,12,5*4,3*8")).makespan());
        assertEquals(96.0, new CplexOptimalSolver(settings()).solve(Instance.parse("96,36,24*2,5*12,3*16")).makespan());
    }

    @Test
    void nonIntegralInstanceUsesDisjunctiveModel() throws Exception {
        Instance in = new Instance(2.5, 1.2, 1.1, 0.7);
        OptimumResult r = new CplexOptimalSolver(settings()).skipIfGreedyMatchesBound(false).solve(in);
        assertEquals(CplexOptimalSolver.Formulation.DISJUNCTIVE, r.formulation());
        assertEquals(new BruteForceSolver().solve(in).makespan(), r.makespan(), 1e-9);
    }

    @Test
    void worstCaseModelReproducesTable1() throws Exception {
        WorstCaseResult r4 = new WorstCaseModel(settings(), WorstCaseModel.Bound.EXACT_OPT).solve(4);
        assertEquals(SolveStatus.OPTIMAL, r4.status());
        assertEquals(9.0 / 8.0, r4.ratio(), 1e-5);
        assertEquals(Instance.parse("8,3,2,2"), r4.instance().integerized(1000, 1e-5).orElseThrow());

        WorstCaseResult r5 = new WorstCaseModel(settings(), WorstCaseModel.Bound.EXACT_OPT).solve(5);
        assertEquals(11.0 / 10.0, r5.ratio(), 1e-5);
    }

    @Test
    void worstCaseModelWithoutCutsGivesSameOptimum() throws Exception {
        WorstCaseResult r = new WorstCaseModel(settings(), WorstCaseModel.Bound.EXACT_OPT).validInequalities(false).solve(4);
        assertEquals(9.0 / 8.0, r.ratio(), 1e-5);
    }

    @Test
    void worstCaseModelWithLowerBound() throws Exception {
        WorstCaseResult r = new WorstCaseModel(settings(), WorstCaseModel.Bound.LOWER_BOUND).solve(6);
        assertEquals(SolveStatus.OPTIMAL, r.status());
        assertEquals(9.0 / 8.0, r.ratio(), 1e-5); // Balogh et al. 2. táblázat, n = 6
    }
}
