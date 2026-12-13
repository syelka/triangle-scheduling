package hu.trianglesched.exact;

import hu.trianglesched.model.Instance;

/**
 * Egymást követő egészekből álló inputok {p, p+1, ..., q} optimuma
 * (Balogh et al. 2024, 3. tétel), valamint az ezekhez tartozó inputok.
 *
 * <ul>
 *   <li>(i) ha p &lt;= floor(q/3) + 1, akkor OPT = ceil((q^2 + q) / 3);</li>
 *   <li>(ii) ha p &gt;= floor(q/3) + 2, akkor OPT = (p+q)^2/4 - p(p-1), ha p ≡ q (mod 2),
 *       illetve (p+q+1)(p+q-1)/4 - p(p-1), ha p ≢ q (mod 2);</li>
 *   <li>(iii) speciálisan OPT(n) = OPT(1, n) = ceil(n(n+1)/3).</li>
 * </ul>
 * A 4. és 6. állítás szerint ezeken az inputokon a Greedy optimális.
 */
public final class ConsecutiveIntegers {

    private ConsecutiveIntegers() {
    }

    /** OPT(p, q) a 3. tétel zárt képlete alapján (0 &lt; p &lt;= q). */
    public static long optimum(long p, long q) {
        if (p <= 0 || p > q) {
            throw new IllegalArgumentException("0 < p <= q szükséges, kaptuk: p=" + p + ", q=" + q);
        }
        if (p <= q / 3 + 1) {
            return ceilDiv(q * q + q, 3);
        }
        long a = p + q;
        if ((p - q) % 2 == 0) {
            return a * a / 4 - p * (p - 1);
        }
        return (a + 1) * (a - 1) / 4 - p * (p - 1);
    }

    /** OPT(n) = ceil(n(n+1)/3). */
    public static long optimum(long n) {
        return optimum(1, n);
    }

    /** Az {p, p+1, ..., q} input. */
    public static Instance instance(int p, int q) {
        double[] sizes = new double[q - p + 1];
        for (int i = 0; i < sizes.length; i++) {
            sizes[i] = p + i;
        }
        return new Instance(sizes);
    }

    private static long ceilDiv(long a, long b) {
        return -Math.floorDiv(-a, b);
    }
}
