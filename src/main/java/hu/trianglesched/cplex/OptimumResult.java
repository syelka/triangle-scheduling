package hu.trianglesched.cplex;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

/**
 * Az optimális makespan kiszámításának eredménye.
 *
 * @param instance     a megoldott input
 * @param formulation  a használt modell
 * @param status       a futás kimenetele
 * @param makespan     a legjobb talált ütemezés makespanje (NaN, ha nincs megoldás); az ütemezést
 *                     a CPLEX által adott sorrendből pontosan újraszámoljuk, így ez nem tartalmaz
 *                     numerikus hibát
 * @param bestBound    a bizonyított alsó korlát az optimumra (CPLEX "best bound" és L_max maximuma)
 * @param schedule     a legjobb talált ütemezés (null, ha nincs)
 * @param seconds      a modellépítés és megoldás ideje másodpercben
 * @param variables    a MILP-modell változóinak száma (0, ha a CPLEX nem futott)
 * @param binaries     ebből a bináris változók száma
 * @param constraints  a MILP-modell feltételeinek száma
 */
public record OptimumResult(Instance instance, CplexOptimalSolver.Formulation formulation,
                            SolveStatus status, double makespan, double bestBound,
                            Schedule schedule, double seconds, int variables, int binaries,
                            int constraints) {

    /** Relatív optimalitási rés: (makespan - bound) / makespan. */
    public double relativeGap() {
        if (!status.hasSolution()) {
            return Double.NaN;
        }
        return Math.max(0.0, (makespan - bestBound) / makespan);
    }
}
