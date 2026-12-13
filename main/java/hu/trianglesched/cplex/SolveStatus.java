package hu.trianglesched.cplex;

import ilog.cplex.IloCplex;

/** Egy CPLEX-futás kimenetele, a dolgozat táblázataihoz egyszerűsítve. */
public enum SolveStatus {
    /** CPLEX bizonyította az optimalitást (a beállított MIP gap-en belül). */
    OPTIMAL,
    /** A megoldás optimális, mert eléri az L_max alsó korlátot (CPLEX futtatása nélkül is). */
    OPTIMAL_BY_BOUND,
    /** Van megengedett megoldás, de az optimalitás nem bizonyított (pl. időkorlát). */
    FEASIBLE,
    /** A modell nem megengedett (ez helyes modellnél nem fordulhat elő). */
    INFEASIBLE,
    /** Az időkorláton belül nem született megoldás. */
    NO_SOLUTION;

    public boolean isProvenOptimal() {
        return this == OPTIMAL || this == OPTIMAL_BY_BOUND;
    }

    public boolean hasSolution() {
        return this == OPTIMAL || this == OPTIMAL_BY_BOUND || this == FEASIBLE;
    }

    static SolveStatus of(IloCplex.Status status, boolean hasIncumbent) {
        if (status == IloCplex.Status.Optimal) {
            return OPTIMAL;
        }
        if (status == IloCplex.Status.Infeasible) {
            return INFEASIBLE;
        }
        return hasIncumbent ? FEASIBLE : NO_SOLUTION;
    }
}
