package hu.trianglesched.experiments;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.HashMap;
import java.util.Map;

/**
 * Balogh et al. (2024) 5. fejezetének rekurzív alsókorlát-konstrukciója, az optimális ütemezéssel
 * együtt.
 *
 * <p>Alapsorozat (32 elem): T_0 = 96, 36, 24, 24, 5×12, 3×16. Optimális ütemezése (5. ábra): a 96-os
 * munka a 0 időpontban, a 24, 36, 24 a 24, 48, 72 időpontban, és mindegyik "nagy" munka után
 * 3, 5, 3, 5, 3, 5, 3 következik; így mind a 32 rés 3 hosszú, OPT(T_0) = 96.
 *
 * <p>Rekurzió: T-t max(T)/min(T)-szeresére skálázva a rések hossza max(T) lesz, és mindegyik résbe
 * T egy példánya kerül a legnagyobb eleme nélkül, ugyanabban az elrendezésben:
 * T_{k+1} = (T_k · max/min) ∪ (|T_k| darab T_k \ {max}), |T_{k+1}| = |T_k|^2,
 * OPT(T_{k+1}) = 3 · |T_{k+1}| (l · g^{2^{k+1}}, l = 3, g = 32).
 *
 * <p>Az optimum értékét itt nem csak a képlet adja: {@link #optimalSchedule} egy explicit,
 * megengedett ütemezést állít elő, amelynek makespanje egyenlő az n · p_min triviális alsó
 * korláttal – ez CPLEX nélkül is bizonyítja az optimalitást.
 */
public final class RecursiveConstruction {

    /** Az alapsorozat optimális ütemezésének időrendi méretsorozata. */
    private static final double[] BASE_SEQUENCE = {
            96, 3, 5, 3, 5, 3, 5, 3,
            24, 3, 5, 3, 5, 3, 5, 3,
            36, 3, 5, 3, 5, 3, 5, 3,
            24, 3, 5, 3, 5, 3, 5, 3};

    private RecursiveConstruction() {
    }

    /** Az alapsorozat (32 elem). */
    public static Instance base() {
        return step(0);
    }

    /** A k. lépés sorozata (k = 0, 1, 2; k = 3 már 2^40 elem lenne). */
    public static Instance step(int k) {
        return new Instance(timeSequence(k));
    }

    /** A k. lépés sorozatának méretei az optimális ütemezés időrendjében. */
    public static double[] timeSequence(int k) {
        if (k < 0 || k > 2) {
            throw new IllegalArgumentException("A lépésszám 0, 1 vagy 2 lehet (k = 3 esetén 2^40 elem lenne).");
        }
        double[] seq = BASE_SEQUENCE.clone();
        for (int i = 0; i < k; i++) {
            seq = next(seq);
        }
        return seq;
    }

    /**
     * Egy rekurziós lépés az időrendi sorozaton: minden e elem helyére [e · max/min] és utána
     * a teljes sorozat az első (legnagyobb) eleme nélkül kerül.
     */
    static double[] next(double[] seq) {
        int n = seq.length;
        double max = Double.NEGATIVE_INFINITY;
        double min = Double.POSITIVE_INFINITY;
        for (double v : seq) {
            max = Math.max(max, v);
            min = Math.min(min, v);
        }
        double factor = max / min;
        double[] out = new double[n * n];
        int idx = 0;
        for (double e : seq) {
            out[idx++] = e * factor;
            System.arraycopy(seq, 1, out, idx, n - 1);
            idx += n - 1;
        }
        return out;
    }

    /**
     * Az optimális ütemezés munkasorrendje a {@link #step(int)} példány indexeivel. Az
     * {@link Instance#perturbed} által kapott példányra is alkalmazható, ha a perturbáció nem
     * változtatja meg a méretek sorrendjét (pl. eps = 4, 1, 1, 0).
     */
    public static int[] optimalOrder(int k) {
        double[] seq = timeSequence(k);
        Instance inst = new Instance(seq);
        Map<Double, Integer> next = new HashMap<>();
        for (int j = inst.n() - 1; j >= 0; j--) {
            next.put(inst.p(j), j); // az adott méretű munkák közül a legkisebb index
        }
        int[] order = new int[seq.length];
        for (int t = 0; t < seq.length; t++) {
            int j = next.get(seq[t]);
            order[t] = j;
            next.put(seq[t], j + 1);
        }
        return order;
    }

    /**
     * Az optimális sorrendhez tartozó legkorábbi kezdésű ütemezés az adott példányon (amely
     * {@link #step(int)} vagy annak sorrendtartó perturbációja).
     */
    public static Schedule optimalSchedule(Instance inst, int k) {
        return Schedule.earliestStarts(inst, optimalOrder(k));
    }

    /** Az optimum képlettel: l · g^(2^k), l = 3, g = 32. */
    public static double optimum(int k) {
        long n = 32;
        for (int i = 0; i < k; i++) {
            n *= n;
        }
        return 3.0 * n;
    }
}
