package hu.trianglesched.cplex;

import hu.trianglesched.experiments.ExactSolver;
import hu.trianglesched.model.Instance;

/**
 * A {@link CplexOptimalSolver} illesztése a kísérletfuttató {@link ExactSolver} interfészéhez.
 * A Greedy = L_max rövidítést kikapcsolja: ha a kísérlet meghívja, a CPLEX mindig lefut, így a
 * mért idő és a modellméret valóban a CPLEX-re vonatkozik.
 */
public final class CplexExactSolver implements ExactSolver {

    private final CplexOptimalSolver solver;
    private final String name;

    public CplexExactSolver(CplexSettings settings, CplexOptimalSolver.Formulation formulation) {
        this.solver = new CplexOptimalSolver(settings, formulation).skipIfGreedyMatchesBound(false);
        this.name = switch (formulation) {
            case TIME_INDEXED -> "CPLEX/időindexelt";
            case DISJUNCTIVE -> "CPLEX/diszjunktív";
            case AUTO -> "CPLEX";
        };
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Result solve(Instance inst) throws Exception {
        OptimumResult r = solver.solve(inst);
        return new Result(r.makespan(), r.bestBound(), r.status().isProvenOptimal(), r.seconds(), r.variables(),
                r.binaries(), r.constraints());
    }
}
