package hu.trianglesched.cplex;

import ilog.concert.IloException;
import ilog.cplex.IloCplex;

/**
 * A CPLEX futtatási paraméterei. Láncolható setterekkel:
 * {@code new CplexSettings().timeLimit(60).threads(4).verbose(true)}.
 */
public final class CplexSettings {

    private double timeLimitSeconds = 60.0;
    private int threads = 0;              // 0 = CPLEX dönt
    private double relativeMipGap = 1e-9; // gyakorlatilag pontos optimum
    private boolean verbose = false;
    private String exportPath = null;     // pl. "model.lp" – a modell kiírása fájlba
    private boolean warmStart = true;     // Greedy megoldás MIP startként

    public double timeLimit() {
        return timeLimitSeconds;
    }

    public CplexSettings timeLimit(double seconds) {
        this.timeLimitSeconds = seconds;
        return this;
    }

    public int threads() {
        return threads;
    }

    public CplexSettings threads(int threads) {
        this.threads = threads;
        return this;
    }

    public double relativeMipGap() {
        return relativeMipGap;
    }

    public CplexSettings relativeMipGap(double gap) {
        this.relativeMipGap = gap;
        return this;
    }

    public boolean verbose() {
        return verbose;
    }

    public CplexSettings verbose(boolean verbose) {
        this.verbose = verbose;
        return this;
    }

    public String exportPath() {
        return exportPath;
    }

    public CplexSettings exportPath(String path) {
        this.exportPath = path;
        return this;
    }

    public boolean warmStart() {
        return warmStart;
    }

    public CplexSettings warmStart(boolean warmStart) {
        this.warmStart = warmStart;
        return this;
    }

    /** A beállítások alkalmazása egy {@link IloCplex} példányra. */
    void apply(IloCplex cplex) throws IloException {
        cplex.setParam(IloCplex.Param.TimeLimit, timeLimitSeconds);
        cplex.setParam(IloCplex.Param.MIP.Tolerances.MIPGap, relativeMipGap);
        if (threads > 0) {
            cplex.setParam(IloCplex.Param.Threads, threads);
        }
        if (!verbose) {
            cplex.setOut(null);
            cplex.setWarning(null);
        }
    }
}
