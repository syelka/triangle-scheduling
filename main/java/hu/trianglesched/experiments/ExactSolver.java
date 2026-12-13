package hu.trianglesched.experiments;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.exact.BruteForceSolver;
import hu.trianglesched.model.Instance;

/**
 * Pontos megoldó a kísérletekhez: egy input optimális makespanjét számolja ki (vagy időkorlát
 * esetén a legjobb talált megoldást és egy alsó korlátot adja).
 *
 * <p>Két megvalósítása van: a CPLEX-alapú ({@code hu.trianglesched.cplex.CplexExactSolver}) és a
 * CPLEX nélküli korlátozás és szétválasztás ({@link #bruteForce}). A kísérletfuttató csak ezt az
 * interfészt ismeri, így a CPLEX-et nem használó kísérletek a cplex.jar nélkül is futnak.
 */
public interface ExactSolver {

    /**
     * @param makespan    a legjobb talált ütemezés makespanje
     * @param bound       bizonyított alsó korlát az optimumra
     * @param proven      igaz, ha a megoldás bizonyítottan optimális
     * @param seconds     a megoldás ideje másodpercben
     * @param variables   a modell változóinak száma (0, ha nincs modell)
     * @param binaries    ebből a bináris változók száma
     * @param constraints a modell feltételeinek száma
     */
    record Result(double makespan, double bound, boolean proven, double seconds, int variables, int binaries,
                  int constraints) {
    }

    /** A megoldó neve a táblázatokhoz. */
    String name();

    Result solve(Instance inst) throws Exception;

    /** CPLEX nélküli pontos megoldó adott csomópontkorláttal. */
    static ExactSolver bruteForce(long nodeLimit) {
        return new ExactSolver() {
            @Override
            public String name() {
                return "B&B";
            }

            @Override
            public Result solve(Instance inst) {
                long t0 = System.nanoTime();
                BruteForceSolver.Result r = new BruteForceSolver(nodeLimit).solve(inst);
                double seconds = (System.nanoTime() - t0) / 1e9;
                double bound = r.optimal() ? r.makespan() : LowerBounds.prefixMax(inst);
                return new Result(r.makespan(), bound, r.optimal(), seconds, 0, 0, 0);
            }
        };
    }
}
