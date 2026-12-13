package hu.trianglesched.bounds;

import hu.trianglesched.model.Instance;

/**
 * Alsó korlátok az optimális makespanre.
 */
public final class LowerBounds {

    private LowerBounds() {
    }

    /**
     * Dürr et al. (2018), 1. lemma: OPT &gt;= 2S + m, ahol S a kisebbik fele munkák összmérete,
     * m pedig páratlan n esetén a középső elem (páros n-nél 0).
     *
     * <p>Képlettel: S = p_{ceil(n/2)+1} + ... + p_n, azaz a floor(n/2) legkisebb elem összege, és
     * m = p_{(n+1)/2} páratlan n-re. A bizonyítás ötlete: minden rést a két szomszédos munka közül a
     * kisebbikhez rendelünk; egy munkához legfeljebb két rés tartozhat, és n rés van.
     */
    public static double durr(Instance inst) {
        return prefixBound(inst, inst.n());
    }

    /**
     * Balogh et al. (2024), 5. fejezet: L_max = max_i (2 S_i + m_i), ahol S_i és m_i a Dürr-féle
     * korlát a legnagyobb i elemből álló részhalmazra. Ez sosem gyengébb, mint {@link #durr}
     * és p_1, ezért a cikk ezt használja.
     */
    public static double prefixMax(Instance inst) {
        // O(n) számolás: a k hosszú prefix "kisebbik fele" a ceil(k/2)+1..k pozíciók (1-től).
        int n = inst.n();
        double[] prefix = new double[n + 1];
        for (int i = 0; i < n; i++) {
            prefix[i + 1] = prefix[i] + inst.p(i);
        }
        double best = 0;
        for (int k = 1; k <= n; k++) {
            best = Math.max(best, bound(inst, prefix, k));
        }
        return best;
    }

    /** A Dürr-féle korlát a legnagyobb k elemre. */
    public static double prefixBound(Instance inst, int k) {
        double s = 0;
        int half = k / 2;
        for (int pos = k - half; pos < k; pos++) { // a half darab legkisebb (0-tól indexelve)
            s += inst.p(pos);
        }
        double m = (k % 2 == 1) ? inst.p((k + 1) / 2 - 1) : 0.0;
        return 2 * s + m;
    }

    private static double bound(Instance inst, double[] prefix, int k) {
        int half = k / 2;
        double s = prefix[k] - prefix[k - half];
        double m = (k % 2 == 1) ? inst.p((k + 1) / 2 - 1) : 0.0;
        return 2 * s + m;
    }

    /** Triviális korlát: minden rés legalább p_min, és n rés van; valamint OPT &gt;= p_1. */
    public static double trivial(Instance inst) {
        return Math.max(inst.max(), inst.n() * inst.min());
    }
}
