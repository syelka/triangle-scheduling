package hu.trianglesched.experiments;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.cplex.CplexOptimalSolver;
import hu.trianglesched.cplex.OptimumResult;
import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import ilog.concert.IloException;

import java.util.List;

/**
 * A Greedy és az optimum összevetése egy inputon: ez a dolgozat kísérleteinek egy sora.
 */
public final class Comparison {

    /**
     * @param instance      az input
     * @param greedy        Greedy makespan (Dürr et al. definíciója: első maximális rés, valódi makespan)
     * @param greedyLast    Greedy, utolsó maximális rés választásával
     * @param greedyGapSum  Greedy a Balogh-féle résösszeg-modellben (döntetlen-kezeléstől független)
     * @param lowerBound    L_max alsó korlát
     * @param opt           a legjobb ismert (ill. bizonyítottan optimális) makespan
     * @param optBound      bizonyított alsó korlát az optimumra
     * @param status        az optimum státusza (pl. OPTIMAL, FEASIBLE)
     * @param solver        az optimumot számoló módszer
     * @param seconds       az optimum kiszámításának ideje
     */
    public record Row(Instance instance, double greedy, double greedyLast, double greedyGapSum,
                      double lowerBound, double opt, double optBound, String status, String solver,
                      double seconds) {

        /** Greedy / OPT. Ha az optimum nem bizonyított, ez az arány alsó becslése. */
        public double ratio() {
            return greedy / opt;
        }

        public double ratioToLowerBound() {
            return greedy / lowerBound;
        }

        public boolean greedyOptimal() {
            return greedy <= opt + 1e-9 * opt;
        }

        public static final List<String> CSV_HEADER = List.of(
                "instance", "n", "greedy", "greedy_last", "greedy_gapsum", "lower_bound", "opt", "opt_bound",
                "opt_status", "ratio", "ratio_vs_lb", "binary_tree_ratio", "solver", "seconds");

        public List<Object> csvValues() {
            return List.of(instance.toString(), instance.n(), greedy, greedyLast, greedyGapSum, lowerBound, opt,
                    optBound, status, ratio(), ratioToLowerBound(), instance.binaryTreeRatio(), solver, seconds);
        }
    }

    private Comparison() {
    }

    public static Row withCplex(Instance inst, CplexOptimalSolver solver) throws IloException {
        OptimumResult r = solver.solve(inst);
        return row(inst, r.makespan(), r.bestBound(), r.status().name(), "CPLEX/" + r.formulation(), r.seconds());
    }

    public static Row withBruteForce(Instance inst) {
        long t0 = System.nanoTime();
        BruteForceSolver.Result r = new BruteForceSolver().solve(inst);
        double secs = (System.nanoTime() - t0) / 1e9;
        double bound = r.optimal() ? r.makespan() : LowerBounds.prefixMax(inst);
        return row(inst, r.makespan(), bound, r.optimal() ? "OPTIMAL" : "FEASIBLE", "BruteForce", secs);
    }

    private static Row row(Instance inst, double opt, double bound, String status, String solver, double seconds) {
        double first = new GreedyScheduler(TieBreak.FIRST, LastGapMode.ACTUAL).run(inst).makespan();
        double last = new GreedyScheduler(TieBreak.LAST, LastGapMode.ACTUAL).run(inst).makespan();
        double gapSum = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS).run(inst).makespan();
        return new Row(inst, first, last, gapSum, LowerBounds.prefixMax(inst), opt, bound, status, solver, seconds);
    }
}
